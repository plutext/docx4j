/**
 *  Copyright 2026, Plutext Pty Ltd.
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
package org.docx4j.model.fields;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.McMode;
import org.docx4j.jaxb.McSelection;
import org.docx4j.jaxb.McSplice;
import org.docx4j.jaxb.Context;
import org.docx4j.model.fields.merge.DataFieldName;
import org.docx4j.model.fields.merge.MailMerger.OutputField;
import org.docx4j.model.structure.PageDimensions;
import org.docx4j.model.structure.PageSizePaper;
import org.docx4j.model.structure.SectionWrapper;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.io.SaveToZipFile;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart.AddPartBehaviour;
import org.docx4j.relationships.Relationship;
import org.docx4j.vml.CTTextbox;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.CTFFData;
import org.docx4j.wml.CTFFName;
import org.docx4j.wml.CTFFTextInput;
import org.docx4j.wml.CTFFTextType;
import org.docx4j.wml.CTPageNumber;
import org.docx4j.wml.CTRel;
import org.docx4j.wml.ContentAccessor;
import org.docx4j.wml.ObjectFactory;
import org.docx4j.wml.P;
import org.docx4j.wml.STFFTextType;
import org.docx4j.wml.SectPr;
import org.docx4j.wml.Tc;
import org.jvnet.jaxb.lang.Child;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.xml.bind.JAXBElement;



/**
 * @author jharrop
 * @since 11.5.12
 *
 */
public abstract class AbstractMerger {

	private static Logger log = LoggerFactory.getLogger(AbstractMerger.class);		
	
	protected WordprocessingMLPackage input;
	
	protected AbstractMerger(WordprocessingMLPackage input) {
		this.input=input;
	}

	/**
	 * The merge's position (CR-067 phase 2, measured 2026-10-28, section 13.4): the records, the current one (NEXT and
	 * NEXTIF advance it within a letter), the letter's sequence number (a skipped or a pulled-in record does not
	 * count), whether a SKIPIF skipped the current record, and the field context the evaluators read (the record,
	 * the numbers, the bookmarks SET and ASK define, the caller's answers).
	 *
	 * @since 17.3.5
	 */
	protected static final class MergeState {
		public final List<Map<DataFieldName, String>> data;
		public int index;
		public int sequence = 1;
		public boolean skipped;
		public final FieldContext context;
		/** The record index of each letter produced, in order. */
		public final List<Integer> letters = new ArrayList<Integer>();
		public MergeState(List<Map<DataFieldName, String>> data, FieldContext context) {
			this.data = data;
			this.context = context;
		}
		/** The current record, or an empty one past the end (as a NEXT past the last record merges nothing). */
		public Map<DataFieldName, String> record() {
			return index < data.size() ? data.get(index) : java.util.Collections.<DataFieldName, String>emptyMap();
		}
		/** Moves to the next record within the letter (NEXT, NEXTIF). */
		public void advance() {
			index++;
			record(context, record(), index + 1, sequence);
		}
		static void record(FieldContext context, Map<DataFieldName, String> record, int number, int sequence) {
			Map<String, String> strings = new HashMap<String, String>();
			for (Map.Entry<DataFieldName, String> e : record.entrySet()) {
				if (e.getKey() != null) {
					strings.put(e.getKey().getName(), e.getValue());
					if (e.getKey().getNameAsProvided() != null) strings.put(e.getKey().getNameAsProvided(), e.getValue());
				}
			}
			context.mergeRecord(strings).mergeRecordNumber(number).mergeSequence(sequence);
		}
	}

	protected MergeState state;

	/** The context the merge's field evaluators read: the caller's answers for ASK and FILLIN go here before the merge. @since 17.3.5 */
	public FieldContext getFieldContext() {
		if (fieldContext == null) fieldContext = FieldContext.of(input).readBookmarks();
		return fieldContext;
	}
	private FieldContext fieldContext;

	/** A state for one record, for a merge of a single instance. */
	protected MergeState stateFor(Map<DataFieldName, String> data) {
		MergeState s = new MergeState(java.util.Collections.singletonList(data), getFieldContext());
		MergeState.record(s.context, data, 1, 1);
		return s;
	}

	/**
	 * A MERGEFIELD's {@code \b} and {@code \f} texts around a non-empty value (measured 2026-10-28, CR-067 section
	 * 13.4: "Dear Ann," from {@code \b "Dear " \f ","}; nothing around an empty value), after its other switches.
	 *
	 * @since 17.3.5
	 */
	protected static String withBeforeAndAfter(FieldInstruction instruction, String value) {
		if (value == null || value.isEmpty()) return value;
		String before = instruction.getSwitchValue("\\b"), after = instruction.getSwitchValue("\\f");
		return (before == null ? "" : FieldInstruction.unquote(before)) + value + (after == null ? "" : FieldInstruction.unquote(after));
	}

	/**
	 * A SKIPIF's or NEXTIF's condition against the current record: true, false, or null where it cannot be read
	 * (no operator, a nested field with no result): the field is then left as it is.
	 */
	protected static Boolean conditionOf(FieldRef fr, FieldContext context) throws Docx4JException {
		String instr = FieldEvaluators.instructionOf(fr, context, null);
		if (instr == null) return null;
		return Conditional.test(FieldInstruction.parse(instr), context);
	}
	
	
	/**
	 * A "poor man's" approach, which generates the mail merge  
	 * results as a single docx, and just hopes for the best.
	 * Images and hyperlinks should be ok. But numbering 
	 * will continue, as will footnotes/endnotes. 
	 * @param input
	 * @param data
	 * @param processHeadersAndFooters process headers and footers in FIRST section only.
	 * If you have multiple sections in your input docx, performMerge is a better approach
	 * @return
	 * @throws Docx4JException
	 * @since 11.5.12
	 */
	public WordprocessingMLPackage getConsolidatedResultCrude( 
			List<Map<DataFieldName, String>> data, boolean processHeadersAndFooters) throws Docx4JException {
		
		FormTextFieldNames formTextFieldNames = new FormTextFieldNames(); 		
		
		// create contents destined for the main document part
		FieldsPreprocessor.complexifyFields(input.getMainDocumentPart() );
        if(log.isDebugEnabled()) {
            log.debug("complexified: " + XmlUtils.marshaltoString(input.getMainDocumentPart().getJaxbElement(), true));
        }
		List<List<Object>> mdpResults = performOverList( input.getMainDocumentPart().getContent(), data, formTextFieldNames );

		// headers/footers
		Map<CTRel, JaxbXmlPart> hfTemplates = null;
		BooleanDefaultTrue titlePage = null;
		if (processHeadersAndFooters) {
			// then we need a clone/template of the headers/footers
			// in the first section
			
			hfTemplates = new HashMap<CTRel, JaxbXmlPart>();
			
			SectionWrapper sw = input.getDocumentModel().getSections().get(0);
			SectPr sectPr = sw.getSectPr();
			
			List<CTRel> hdrFtrRefs = sectPr.getEGHdrFtrReferences();
			titlePage = sectPr.getTitlePg();
			
			for (CTRel rel : hdrFtrRefs) {
				String relId = rel.getId();
				log.debug("for h|f relId: " + relId);
				
				JaxbXmlPart part = (JaxbXmlPart)input.getMainDocumentPart().getRelationshipsPart().getPart(relId);
				FieldsPreprocessor.complexifyFields(part );

                if(log.isDebugEnabled()) {
                    log.debug("complexified: " + XmlUtils.marshaltoString(part.getJaxbElement(), true));
                }
				
				hfTemplates.put(rel, part);
			}
		}
		
		// Create WordprocessingMLPackage target, by cloning.
		// This save is refused where the input was read short, on purpose (CR-075): the result is
		// a new package with no findings, so this is the one place the loss can be told.
		OpcPackage result = null;
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		SaveToZipFile saver = new SaveToZipFile(input);
		saver.save(baos);
		byte[] template = baos.toByteArray();
		WordprocessingMLPackage target = WordprocessingMLPackage.load(
				new ByteArrayInputStream(template));
		
		
		// populate main document part
		SectPr documentSeparator = getDocumentSeparator(target);
		if (processHeadersAndFooters) {
			if (titlePage!=null
					&& titlePage.isVal()) {
				documentSeparator.setTitlePg(titlePage);
			}
			documentSeparator.getEGHdrFtrReferences().clear();
		}
		target.getMainDocumentPart().getContent().clear();
		
		/*
		 * What we're doing, effectively, is doing the 
		 * main content in a single hit (ie for all
		 * instances), and then, for each instance,
		 * doing the headers/footers.
		 * 
		 * It is this way because that is how the code
		 * has evolved.
		 * 
		 * Since we have to do the headers/footers 
		 * instance by instance, it would probably
		 * be neater to do the main content at 
		 * the same time (ie instead of using 
		 * performOverList at the start of this method).
		 */
		
		int i = 0;
		for (List<Object> content : mdpResults) {
			
						
			// now inject the content
			target.getMainDocumentPart().getContent().addAll(content);

            if(log.isDebugEnabled()) {
                log.debug(XmlUtils.marshaltoString(target.getMainDocumentPart().getJaxbElement(), true, true));
            }
			
			SectPr thisSection = XmlUtils.deepCopy(documentSeparator);
			Object last = lastBlock(content);
			if (i == mdpResults.size() - 1) {
				// The last record's section is the document's last: its properties go in the body's sectPr,
				// as Word's merge writes them.  Until 17.3.8 they went in its last paragraph too, so the body's
				// own sectPr followed an empty section: N records made N+1 sections, the last of them a
				// blank page, without the records' headers and footers.  A section break which that
				// paragraph has from the template goes.
				if (last instanceof P && ((P)last).getPPr() != null) {
					((P)last).getPPr().setSectPr(null);
				}
				target.getMainDocumentPart().getJaxbElement().getBody().setSectPr(thisSection);
			} else {
				// add sectPr to final paragraph
				P lastP = null;
				if (last instanceof P) {
					lastP = (P)last;
				} else {
					lastP = Context.getWmlObjectFactory().createP();
					target.getMainDocumentPart().getContent().add(lastP);
				}
				if (lastP.getPPr()==null) {
					lastP.setPPr(Context.getWmlObjectFactory().createPPr());
				}
				lastP.getPPr().setSectPr(thisSection);
			}
			
			if (processHeadersAndFooters) {
				for( CTRel ctRel : hfTemplates.keySet()) {
					
					// Create a suitable part
					JaxbXmlPart part = hfTemplates.get(ctRel);
					JaxbXmlPart clonedPart = null;
					if (part instanceof HeaderPart) {
						clonedPart = new HeaderPart();
						clonedPart.setJaxbElement(Context.getWmlObjectFactory().createHdr());
					} else if (part instanceof FooterPart) {
						clonedPart = new FooterPart();
						clonedPart.setJaxbElement(Context.getWmlObjectFactory().createFtr());
					}
					
					// Populate it (the letter's record; a skipped record has no letter)
					int record = state != null && i < state.letters.size() ? state.letters.get(i) : i;
					if (state != null) {
						state.index = record;
						state.sequence = i + 1;
						state.skipped = false;
						MergeState.record(state.context, state.record(), record + 1, i + 1);
					}
					List<Object> newContent = performOnInstance(
							((ContentAccessor)part).getContent(), 
							data.get(record), formTextFieldNames );	
					((ContentAccessor)clonedPart).getContent().addAll(newContent);
					
					// Add it
					Relationship rel = target.getMainDocumentPart().addTargetPart(clonedPart, AddPartBehaviour.RENAME_IF_NAME_EXISTS);
					
					// Now add CTRel!
					CTRel newHfRef = XmlUtils.deepCopy(ctRel);
					newHfRef.setId(rel.getId());
					
					thisSection.getEGHdrFtrReferences().add(newHfRef);
					
				}
			}
			i++;
		}
		
		
		return target;
	}

	   /**
	    * Word uses the existing sectPr element, but adds 
	    * a page numbering restart to it.  TODO: investigate
	    * what it does with headers/footers.
	 * @param template
	 * @return
	 */
	/** The list's last block, looking through an {@code mc:AlternateContent} into the branch docx4j draws (CR-051 section 10.3, item 8); null for an empty list. */
	private static Object lastBlock(List<?> content) {
		for (int i = content.size() - 1; i >= 0; i--) {
			Object last = XmlUtils.unwrap(content.get(i));
			if (!(last instanceof org.docx4j.mce.AlternateContent)) return last;
			Object inner = lastBlock(McSelection.select((org.docx4j.mce.AlternateContent) last));
			if (inner != null) return inner;
		}
		return null;
	}

	private static SectPr getDocumentSeparator(WordprocessingMLPackage template) {
	    	
		   SectPr sectPr = template.getMainDocumentPart().getJaxbElement().getBody().getSectPr();
		   
		   if (sectPr==null) {
			   // Maybe the last P already contains one?
			   // Presumably Word would reuse this.
			   List all = template.getMainDocumentPart().getContent();
		    	Object last = lastBlock(all);
		    	if (last instanceof P) {
		    		if (((P) last).getPPr()!=null 
		    				&& ((P) last).getPPr().getSectPr() !=null) {
		    			sectPr = ((P) last).getPPr().getSectPr();
		    		}
		    	}			   
		   }
		   
		   if (sectPr==null) {
			   
				// Create a basic sectPr using our Page model
				String papersize= Docx4jProperties.getProperties().getProperty("docx4j.PageSize", "A4");
				log.info("Using paper size: " + papersize);
				
				String landscapeString = Docx4jProperties.getProperties().getProperty("docx4j.PageOrientationLandscape", "false");
				boolean landscape= Boolean.parseBoolean(landscapeString);
				log.info("Landscape orientation: " + landscape);
				
				PageDimensions page = new PageDimensions();
				page.setPgSize(PageSizePaper.valueOf(papersize), landscape);
				
				sectPr = Context.getWmlObjectFactory().createSectPr();
				sectPr.setPgSz(  page.getPgSz() );
				sectPr.setPgMar( page.getPgMar() );				
		   }
		   
		   // <w:pgNumType w:start="1"/>
		   CTPageNumber pageNumber = sectPr.getPgNumType();
		   if (pageNumber==null) {
			   pageNumber = Context.getWmlObjectFactory().createCTPageNumber();
			   sectPr.setPgNumType(pageNumber);
		   }
		   pageNumber.setStart(BigInteger.ONE);
		   
		   return sectPr;
	   }	
	
//	public static List<WordprocessingMLPackage> getResults(WordprocessingMLPackage input, 
//			List<Map<DataFieldName, String>> data) throws Docx4JException {
//		
//		List<WordprocessingMLPackage> pkgs = new ArrayList<WordprocessingMLPackage>();
//		
//		// Just MDP for now
//		FieldsPreprocessor.complexifyFields(input.getMainDocumentPart() );
//		List<List<Object>> results = performOverList(input.getMainDocumentPart().getContent(), data );
//		
//		// Prepare for cloning
//		OpcPackage result = null;
//		
//		// Zip it up
//		ByteArrayOutputStream baos = new ByteArrayOutputStream();
//		SaveToZipFile saver = new SaveToZipFile(input);
//		saver.save(baos);
//		byte[] template = baos.toByteArray();
//		
//		for (List<Object> content : results) {
//			
//			WordprocessingMLPackage target = WordprocessingMLPackage.load(
//					new ByteArrayInputStream(template));
//			pkgs.add(target);			
//			
//			// now inject the content
//			target.getMainDocumentPart().getContent().clear();
//			target.getMainDocumentPart().getContent().addAll(content);
//		}
//		
//		return pkgs;
//	}

	/**
	 * Perform merge on a single instance.
	 * 
	 * This is the best approach, if your input has headers/footers in
	 * multiple sections.
	 * 
	 * If you are using MergeDocx, you can use that to join the 
	 * instances into a single docx.
	 * 
	 * WARNING: The input docx will be modified, so input a copy if that is a problem.
	 * This is left to the user, since that can potentially be more efficient, than
	 * doing it here.
	 * 
	 * @param input
	 * @param data
	 * @param processHeadersAndFooters
	 * @return
	 * @throws Docx4JException
	 */
	public void performMerge( 
			Map<DataFieldName, String> data, boolean processHeadersAndFooters ) throws Docx4JException {
		
		// HOWTO Clone the input docx
//		ByteArrayOutputStream baos = new ByteArrayOutputStream();
//		SaveToZipFile saver = new SaveToZipFile(input);
//		saver.save(baos);
//		byte[] template = baos.toByteArray();
//		WordprocessingMLPackage target = WordprocessingMLPackage.load(
//				new ByteArrayInputStream(template));
		
		// Required where converting MERGEFIELD to FORMTEXT
		FormTextFieldNames formTextFieldNames = new FormTextFieldNames(); 
		
		// MDP
		FieldsPreprocessor.complexifyFields(input.getMainDocumentPart() );
//		log.debug("\n\n COMPLEXIFIED " + input.getMainDocumentPart().getPartName().getName() + "\n\n"
//				+ input.getMainDocumentPart().getXML() + "\n");
		state = stateFor(data);
		List<Object> mdpResults = performOnInstance( input.getMainDocumentPart().getContent(), data, formTextFieldNames );
		input.getMainDocumentPart().getContent().clear();
		input.getMainDocumentPart().getContent().addAll(mdpResults);
		
		if (processHeadersAndFooters) {
			
			RelationshipsPart rp = input.getMainDocumentPart().getRelationshipsPart();
			for ( Relationship r : rp.getJaxbElement().getRelationship()  ) {
				
				if (r.getType().equals(Namespaces.HEADER)
						|| r.getType().equals(Namespaces.FOOTER)) {
					
					JaxbXmlPart part = (JaxbXmlPart)rp.getPart(r);

                    if(log.isDebugEnabled()) {
                        log.debug("\n\n BEFORE " + part.getPartName().getName() + "\n\n"
                                + XmlUtils.marshaltoString(part.getJaxbElement(), true, true) + "\n");
                    }
					
					FieldsPreprocessor.complexifyFields(part );

                    if(log.isDebugEnabled()) {
                        log.debug("\n\n COMPLEXIFIED " + part.getPartName().getName() + "\n\n"
                                + XmlUtils.marshaltoString(part.getJaxbElement(), true, true) + "\n");
                    }
					
					List<Object> results = performOnInstance(
							((ContentAccessor)part).getContent(), data, formTextFieldNames );
					((ContentAccessor)part).getContent().clear();
					((ContentAccessor)part).getContent().addAll(results);

                    if(log.isDebugEnabled()) {
                        log.debug("\n\n AFTER " + part.getPartName().getName() + "\n\n"
                                + XmlUtils.marshaltoString(part.getJaxbElement(), true, true) + "\n");
                    }
					
				}			
			}		
		}
			
			
	}
	
    
	
	/**
	 * The idea is to be able to perform a mail merge
	 * on content from main document part, or a header/footer etc.
	 * 
	 * We return a list of content lists, so that the consumer
	 * can choose whether to produce a single docx (via
	 * MergeDocx or otherwise), or a docx for each item in the list.
	 * 
	 * @param wordMLPackage
	 * @param data
	 * @return
	 * @throws Docx4JException 
	 */
	private List<List<Object>> performOverList( 
			List<Object> contentList, 
			List<Map<DataFieldName, String>> data,
			FormTextFieldNames formTextFieldNames) throws Docx4JException {
		
		List<List<Object>> results = new ArrayList<List<Object>>();
		// one letter per record, unless a SKIPIF skips it; a NEXT or NEXTIF within a letter consumes the next record
		state = new MergeState(data, getFieldContext());
		while (state.index < data.size()) {
			state.skipped = false;
			int record = state.index;
			MergeState.record(state.context, state.record(), state.index + 1, state.sequence);
			List<Object> content = performOnInstance(contentList, data.get(state.index), formTextFieldNames);
			if (!state.skipped) {
				results.add(content);
				state.letters.add(record);
				state.sequence++;
			}
			state.index++;
		}
		
		return results;
	}
	
	protected abstract List<Object> performOnInstance( 
			List<Object> contentList, 
			Map<DataFieldName, String> datamap,
			FormTextFieldNames formTextFieldNames) throws Docx4JException;

	/**
	 * @param fl
	 * @param fieldRefs
	 * @throws Docx4JException
	 */
	protected static void canonicaliseStarts(ComplexFieldLocator fl,
			List<FieldRef> fieldRefs) throws Docx4JException {
		for( P p : fl.getStarts() ) {
			int index;
			// the parent's live list, a Choice's or Fallback's included (CR-051 section 10.3, item 1)
			List<Object> siblings = McSplice.contentOf(p.getParent());
			if (siblings == null) {
				throw new Docx4JException("Unexpected parent: " + (p.getParent() == null ? "null" : p.getParent().getClass().getName()));
			}
			index = siblings.indexOf(p);
			P newP = FieldsPreprocessor.canonicalise(p, fieldRefs);
			newP.setParent(p.getParent());
			if(log.isDebugEnabled()) {
				log.debug("Canonicalised: " + XmlUtils.marshaltoString(newP, true, true));
			}
			siblings.set(index, newP);
		}
	}
	
	
	
	
    /**
     * Remove the field but preserve the paragraph and content around it
     * 
     * @param fr
     */
    protected static void removeSimpleField(FieldRef fr) {
        int end = fr.getParent().getContent().indexOf(fr.getEndRun());
        int begin = fr.getParent().getContent().indexOf(fr.getBeginRun());
        for (int i = end; i >= begin; i--) {
            fr.getParent().getContent().remove(i);
        }
    }

    /**
     * Parse through all content inside the paragraph to concatenate all values inside a text
     * 
     * @param paragraph The paragraph which contains (or not) data
     * @return All text inside the paragraph
     */
    protected static String getTextInsideContent(ContentAccessor paragraph) {
        StringBuilder result = new StringBuilder();
        for (Object content : paragraph.getContent()) {
            if (content instanceof org.docx4j.wml.R) {
                org.docx4j.wml.R run = (org.docx4j.wml.R) content;
                List<Object> runContent = run.getContent();
                for (Object o2 : runContent) {
                    if (o2 instanceof jakarta.xml.bind.JAXBElement) {
                        if (((JAXBElement<?>) o2).getDeclaredType().getName().equals("org.docx4j.wml.Text")) {
                            org.docx4j.wml.Text t = (org.docx4j.wml.Text) ((JAXBElement) o2).getValue();
                            result.append(t.getValue());
                        }
                    } else if(o2 instanceof org.docx4j.wml.Text){
                        org.docx4j.wml.Text t = (org.docx4j.wml.Text) o2;
                        result.append(t.getValue());
                    } 
                }
            }
        }
        return result.toString();
    }

    /**
     * To remove an object from the docx template
     * 
     * @param content Body (or other part) of the template
     * @param needToBeRemoved The object that will be removed from the content
     */
    protected static void recursiveRemove(ContentAccessor content, Object needToBeRemoved) {

//    	if (log.isDebugEnabled() ) {
//    		log.debug("removing " + needToBeRemoved.getClass().getName());
//    	}
    	
    	// we've already removed the simple field
    	// here we'll be removing a paragraph say.
    	// But we can't do that in a tc if its the only p
    	if (needToBeRemoved instanceof P ) {
    		Object parent = ((Child)needToBeRemoved).getParent();
    		if (parent==null) {
    			log.debug("Unknown parent");
    		} else if (parent instanceof Tc) {
    			if (!lastBlockIsAParagraphWithout(((Tc)parent).getContent(), needToBeRemoved)) {
    				// a w:tc must hold a w:p, and its last block must be one, or Word reports the document
    				// corrupt (measured, CR-050's cell rule); so this paragraph stays, emptied. Until 17.3.5
    				// only a cell's sole paragraph was kept: one after a nested table, or between bookmark
    				// markers, went (issues 236, 256)
        			log.debug("preserving p in tc");
        			return;
    			}
    		}
    		log.debug("parent: " + ((Child)needToBeRemoved).getParent().getClass().getName());
    		
    	}
    	
        recursiveRemove(content.getContent(), needToBeRemoved);
    }

    /**
     * Whether a cell's last block would still be a paragraph with {@code without} removed: the last of
     * its paragraphs, tables, block controls, custom XML blocks and altChunks, range markers (a
     * bookmark's end, a comment's) passed over.
     */
    static boolean lastBlockIsAParagraphWithout(List<Object> cell, Object without) {
        for (int i = cell.size() - 1; i >= 0; i--) {
            Object item = cell.get(i);
            if (item == without || XmlUtils.unwrap(item) == without) continue;
            Object v = XmlUtils.unwrap(item);
            if (v instanceof P) return true;
            if (v instanceof org.docx4j.wml.Tbl || v instanceof org.docx4j.wml.SdtBlock
                    || v instanceof org.docx4j.wml.CTCustomXmlBlock || v instanceof org.docx4j.wml.CTAltChunk
                    || v instanceof org.docx4j.mce.AlternateContent) return false;
        }
        return false; // no block left at all
    }

    /** As {@link #recursiveRemove(ContentAccessor, Object)}, through a list: every branch of an {@code mc:AlternateContent} is searched (CR-051 section 10.3, item 7). */
    private static void recursiveRemove(List<Object> content, Object needToBeRemoved) {

        if (content.contains(needToBeRemoved)) {
            content.remove(needToBeRemoved);
            log.debug(".. removed");
            return;
        }

        // TODO REVISIT!  I guess this is just trying to match JAXBElement case
        for (Object object : content) {
            Object value = XmlUtils.unwrap(object);
            if (value instanceof ContentAccessor) {
                recursiveRemove(((ContentAccessor) value).getContent(), needToBeRemoved);
            } else if (value instanceof org.docx4j.mce.AlternateContent) {
                for (Object branch : McSelection.branches((org.docx4j.mce.AlternateContent) value, McMode.ALL)) {
                    recursiveRemove(McSplice.contentOf(branch), needToBeRemoved);
                }
            }
        }
    }	
	
	protected static OutputField fieldFate = OutputField.REMOVED;
	
    /**
     * What to do with the MERGEFIELD in the output docx.
     * 
     * Default is REMOVED.
     * 
     * KEEP_MERGEFIELD will allow you to perform
	 * another merge on the output document.
	 * 
	 * The AS_FORMTEXT options convert the MERGEFIELD to a FORMTEXT field.
	 * This is convenient if you want users to
	 * be able to edit the field, where editing is restricted
	 * to forms. 
	 * 
     * @param fieldFate
     */
    public static void setOutputField(OutputField fieldFate) {
    	AbstractMerger.fieldFate = fieldFate;
    }


	protected static void setFormFieldProperties(FieldRef fr, String ffName, String ffTextInputFormat) {
		
		ObjectFactory wmlObjectFactory = Context.getWmlObjectFactory();
		
	        // Create object for ffData
	        CTFFData ffdata = wmlObjectFactory.createCTFFData(); 
	        fr.setFormFieldProperties(ffdata);
	        
	            // Create object for name (wrapped in JAXBElement) 
	            CTFFName ffname = wmlObjectFactory.createCTFFName(); 
	            JAXBElement<org.docx4j.wml.CTFFName> ffnameWrapped = wmlObjectFactory.createCTFFDataName(ffname); 
	            ffdata.getNameOrEnabledOrCalcOnExit().add( ffnameWrapped); 
	                ffname.setVal(ffName); 
	                
	            // Create object for enabled (wrapped in JAXBElement) 
	            BooleanDefaultTrue booleandefaulttrue = wmlObjectFactory.createBooleanDefaultTrue(); 
	            JAXBElement<org.docx4j.wml.BooleanDefaultTrue> booleandefaulttrueWrapped = wmlObjectFactory.createCTFFDataEnabled(booleandefaulttrue); 
	            ffdata.getNameOrEnabledOrCalcOnExit().add( booleandefaulttrueWrapped); 
	            
	            // Create object for calcOnExit (wrapped in JAXBElement) 
	            BooleanDefaultTrue booleandefaulttrue2 = wmlObjectFactory.createBooleanDefaultTrue(); 
	            JAXBElement<org.docx4j.wml.BooleanDefaultTrue> booleandefaulttrueWrapped2 = wmlObjectFactory.createCTFFDataCalcOnExit(booleandefaulttrue2); 
	            ffdata.getNameOrEnabledOrCalcOnExit().add( booleandefaulttrueWrapped2); 
	            
	            // Create object for textInput (wrapped in JAXBElement) 
	            CTFFTextInput fftextinput = wmlObjectFactory.createCTFFTextInput(); 
	            JAXBElement<org.docx4j.wml.CTFFTextInput> fftextinputWrapped = wmlObjectFactory.createCTFFDataTextInput(fftextinput); 
	            ffdata.getNameOrEnabledOrCalcOnExit().add( fftextinputWrapped); 
	            
	            //Set type to regular
	            CTFFTextType ffTextType = wmlObjectFactory.createCTFFTextType();
	            ffTextType.setVal(STFFTextType.REGULAR);
	            fftextinput.setType(ffTextType);
	            
	            if (ffTextInputFormat!=null) {
	            
	                // Create object for format
	                CTFFTextInput.Format fftextinputformat = wmlObjectFactory.createCTFFTextInputFormat(); 
	                fftextinput.setFormat(fftextinputformat); 
	                    fftextinputformat.setVal( ffTextInputFormat);  // eg "UPPERCASE"
	            }
	}
	
	/**
	 * If we're converting MERGEFIELD to FORMTEXT, it is
	 * desirable to make the w:fldChar/w:ffData/w:name
	 * unique within the docx (though Word 2010 can still open the docx if they
	 * aren't), and to remove spaces 
	 * 
	 * @author jharrop
	 * @since 3.0.0
	 */
	protected static class FormTextFieldNames {
		
		// MS-OE376 says Word only allows strings of length at most 40 for the name attribute.
		
		// Also, by experiment (in Word 2010), only alphanumberic characters and "_" are allowed 
		// (no spaces, other symbols/punctuation etc),
		// and it can't start with a numeral.  Comparison is case insensitive.
		// Some UTF-8 characters are allowed eg ϣ
		Pattern pattern = java.util.regex.Pattern.compile("[^a-zA-Z0-9]");
		
		// http://webapp.docx4java.org/OnlineDemo/ecma376/WordML/bookmarkStart.html
		// says:
		//    If multiple bookmarks in a document share the same name, then the first bookmark 
		//    (defined by the location of the bookmarkStart element in document order) shall 
		//    be maintained, and all subsequent bookmarks should be ignored.
		
		// By experiment (inserting a cross ref) it looks like Word 2010 actually ignores the first!
		// Not that that matters here, since we make the field names unique
		
		private FormTextFieldNameSet names = new FormTextFieldNameSet(); 
		
		public FormTextFieldNames() {
			// TODO Auto-generated constructor stub
		}

		public String generateName(String input) {
			
			// Strip characters
			String unpunctuated = pattern.matcher(input).replaceAll("_");			
			
			// Ensure it starts with a letter
			char c = unpunctuated.charAt(0);
			if('0'<=c && c<='9') {
				unpunctuated = "z" + unpunctuated;
			} else if(c=='_') {
				unpunctuated = "z" + unpunctuated;
			}
			
			if (names.contains(unpunctuated)) {
				// Then make unique
				int i = 2;
				String newName = null;
		    	do {
		    		newName = unpunctuated + i;
		    		i++;
		    		
		    	} while (names.contains(newName));
		    	unpunctuated = newName;
			}
			
			// Add to FormTextFieldNameSet
	    	names.add(unpunctuated);
			
	    	return unpunctuated;
		}
		
		/**
		 * Case insensitive key
		 * (matching http://www.w3.org/TR/css3-fonts/#font-family-casing
		 */
		private static class FormTextFieldNameSet extends HashSet<String> {

		    @Override
		    public boolean add(String key) {
		       log.debug("Added '" + key.toLowerCase() + "'");	
		       return super.add(key.toLowerCase());
		    }

		    // not @Override because that would require the key parameter to be of type Object
		    public boolean contains(String key) {
		       return super.contains(key.toLowerCase());
		    }
		}	
		
	}
	
	
//	public static boolean isMergeField(String type) {
//	
//		if (type.contains("MERGEFIELD")) {
//			return true;
//		} else {
//			return false;
//		}
//	}
	

}
