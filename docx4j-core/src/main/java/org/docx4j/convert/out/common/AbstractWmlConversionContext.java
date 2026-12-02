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
package org.docx4j.convert.out.common;

import java.util.Map;

import org.docx4j.convert.out.AbstractConversionSettings;
import org.docx4j.convert.out.ConversionHyperlinkHandler;
import org.docx4j.convert.out.common.writer.AbstractMessageWriter;
import org.docx4j.fonts.RunFontSelector;
import org.docx4j.model.PropertyResolver;
import org.docx4j.model.styles.StyleTree;
import org.docx4j.openpackaging.exceptions.CyclicStylesException;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.wml.PPr;
import org.docx4j.wml.STFldCharType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * See /docs/developer/Convert_Out.docx for an overview of
 * the design.
 * 
 * @author Alberto
 *
 */
public abstract class AbstractWmlConversionContext extends AbstractConversionContext {
	
	private static Logger log = LoggerFactory.getLogger(AbstractWmlConversionContext.class);
	
	
	private Map<String, Writer.TransformState> transformStates = null;
	private AbstractWriterRegistry writerRegistry = null;
	
	//The part for the part tracker 
	protected Part currentPart = null;
	
	//The level of the current complex field definitions
	protected int complexFieldDefinitionLevel = 0;
	
	//The counters for the footnote and endnote number 
	protected int footnoteNumberCounter = 0;
	protected int endnoteNumberCounter = 0;
	
	//The section information that gets converted
	protected ConversionSectionWrappers conversionSectionWrappers = null;
	
	//Shortcut to the style tree of the document 
	protected StyleTree styleTree = null;
	
	private RunFontSelector runFontSelector = null;
	
	protected AbstractWmlConversionContext(AbstractWriterRegistry writerRegistry, 
			AbstractMessageWriter messageWriter, AbstractConversionSettings conversionSettings, 
			WordprocessingMLPackage wmlPackage, ConversionSectionWrappers conversionSectionWrappers,
			RunFontSelector runFontSelector) throws CyclicStylesException {
		
		super(messageWriter, conversionSettings, wmlPackage);
		
		this.writerRegistry = initializeWriterRegistry(writerRegistry);
		this.transformStates = initializeTransformStates();
		this.conversionSectionWrappers = conversionSectionWrappers;
		this.styleTree = initializeStyleTree();
		this.runFontSelector = runFontSelector; 		
	}

	@Override
	protected OpcPackage initializeOpcPackage(AbstractConversionSettings conversionSettings, OpcPackage opcPackage) {
	OpcPackage ret = super.initializeOpcPackage(conversionSettings, opcPackage);
		if (!(ret instanceof WordprocessingMLPackage)) {
			throw new IllegalArgumentException("The opcPackage isn't a WordprocessingMLPackage, it is a " + ret.getClass().getName());
		}
		return ret;
	}

	protected AbstractWriterRegistry initializeWriterRegistry(AbstractWriterRegistry registry) {
		return registry;
	}
	
	protected Map<String, Writer.TransformState> initializeTransformStates() {
		return getWriterRegistry().createTransformStates();
	}
	
	protected StyleTree initializeStyleTree() throws CyclicStylesException {
		//catching and swallowing an exception here isn't good,
		//that would cause later on a NPE
		return getWmlPackage().getMainDocumentPart().getStyleTree();
	}
	
	public Writer.TransformState getTransformState(String name) {
		return (transformStates != null ? transformStates.get(name) : null);
	}
	
	public WordprocessingMLPackage getWmlPackage() {
		return (WordprocessingMLPackage)getOpcPackage();
	}
	
	public AbstractWriterRegistry getWriterRegistry() {
		return writerRegistry;
	}

	/** The names of the bookmarks in the document, or null where they could not be
	 *  collected; see {@link #hasBookmark(String)}. */
	private java.util.Set<String> bookmarkNames = null;
	private boolean bookmarkNamesCollected = false;

	/**
	 * Whether the document contains a bookmark of this name, so that a field
	 * referring to it (PAGEREF, REF, a TOC entry) can be rendered as a reference at
	 * all.
	 *
	 * <p>Editing routinely leaves a table of contents pointing at headings the document
	 * no longer has.  An {@code fo:page-number-citation} whose {@code ref-id} never
	 * resolves is painted as nothing at all, so a document of that shape lost every one
	 * of its page numbers.  A writer therefore asks first, and where the answer is no
	 * makes no reference: since 17.3.1 the FO writer prints Word's error text there
	 * ({@link #isMissingBookmark(String)}), and HTML keeps the cached result.  (Until
	 * 17.3.1 this said Word paints the cached result; Word's PDF export prints the error
	 * text.)</p>
	 *
	 * <p>Only the main document part is searched, which is where a bookmark a field
	 * can reach lives; where it cannot be searched the answer is yes, leaving the
	 * behaviour as it was.</p>
	 *
	 * @since 17.1.0
	 */
	public boolean hasBookmark(String name) {
		if (!bookmarkNamesCollected) {
			bookmarkNamesCollected = true;
			try {
				org.docx4j.finders.RangeFinder finder = new org.docx4j.finders.RangeFinder();
				// DRAW: a reference is made to what the exporter draws (CR-046 phase 3)
				new org.docx4j.TraversalUtil(getWmlPackage().getMainDocumentPart().getContent(), finder, org.docx4j.jaxb.McMode.DRAW);
				java.util.Set<String> names = new java.util.HashSet<String>();
				for (org.docx4j.wml.CTBookmark bm : finder.getStarts()) {
					if (bm.getName() != null) names.add(bm.getName());
				}
				bookmarkNames = names;
			} catch (Exception e) {
				log.warn("Couldn't collect the document's bookmarks: " + e.getMessage());
			}
		}
		return bookmarkNames == null || bookmarkNames.contains(name);
	}
	
	/** The bookmark names of every story, lower-cased; see {@link #isMissingBookmark(String)}. */
	private java.util.Set<String> allBookmarkNames = null;
	private boolean allBookmarkNamesCollected = false;

	/**
	 * Whether the document holds no bookmark of this name at all, as Word looks for one: by
	 * name ignoring case, in the body, the headers and footers, and the notes.  Word's PDF
	 * export refreshes a REF or PAGEREF field, and where its bookmark is missing prints its
	 * own error text rather than the result the field cached (word-layout-rules.md &#xa7;4.4,
	 * "A reference whose bookmark is gone"); {@link #hasBookmark(String)}, which only decides
	 * whether a reference can be made, is the narrower question.  Where the bookmarks cannot
	 * be collected the answer is false, leaving the field as it was.
	 *
	 * @since 17.3.1
	 */
	public boolean isMissingBookmark(String name) {
		if (name == null) return false;
		if (!allBookmarkNamesCollected) {
			allBookmarkNamesCollected = true;
			try {
				/* the document as it was handed over, not the preprocessed copy: FieldsCombiner
				 * collapses a complex field whole, and a bookmark between its begin and separate -
				 * where Word puts a form field's own bookmark - went with it (corpus document 2823,
				 * REF Text1 to a FORMTEXT, which Word resolves).  READ: Word looks in the branch it
				 * reads, the Choice it understands, which is the one read for text (CR-046 phase 3). */
				WordprocessingMLPackage pkg = getConversionSettings() != null
						&& getConversionSettings().getOpcPackage() instanceof WordprocessingMLPackage
						? (WordprocessingMLPackage) getConversionSettings().getOpcPackage() : getWmlPackage();
				org.docx4j.finders.RangeFinder finder = new org.docx4j.finders.RangeFinder();
				new org.docx4j.TraversalUtil(pkg.getMainDocumentPart().getContent(), finder);
				for (org.docx4j.openpackaging.parts.Part part : pkg.getParts().getParts().values()) {
					if (part instanceof org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart) {
						new org.docx4j.TraversalUtil(((org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart) part).getContent(), finder);
					} else if (part instanceof org.docx4j.openpackaging.parts.WordprocessingML.FooterPart) {
						new org.docx4j.TraversalUtil(((org.docx4j.openpackaging.parts.WordprocessingML.FooterPart) part).getContent(), finder);
					} else if (part instanceof org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart
							&& ((org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart) part).getJaxbElement() != null) {
						new org.docx4j.TraversalUtil(((org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart) part).getJaxbElement().getFootnote(), finder);
					} else if (part instanceof org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart
							&& ((org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart) part).getJaxbElement() != null) {
						new org.docx4j.TraversalUtil(((org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart) part).getJaxbElement().getEndnote(), finder);
					}
				}
				java.util.Set<String> names = new java.util.HashSet<String>();
				for (org.docx4j.wml.CTBookmark bm : finder.getStarts()) {
					if (bm.getName() != null) names.add(bm.getName().toLowerCase(java.util.Locale.ROOT));
				}
				allBookmarkNames = names;
			} catch (Exception e) {
				log.warn("Couldn't collect the document's bookmarks: " + e.getMessage());
			}
		}
		return allBookmarkNames != null && !allBookmarkNames.contains(name.toLowerCase(java.util.Locale.ROOT));
	}

	/** {@link #getCompatibilityOptions()}, read once per conversion. */
	private org.docx4j.model.CompatibilityOptions compatibilityOptions = null;

	/**
	 * The document's {@code w:settings/w:compat} layout switches, each resolved to the
	 * value the document states or, where it states none, to the value its
	 * {@code compatibilityMode} implies.  Read once per conversion.
	 *
	 * @since 17.1.0
	 */
	public org.docx4j.model.CompatibilityOptions getCompatibilityOptions() {
		if (compatibilityOptions == null) {
			compatibilityOptions = org.docx4j.model.CompatibilityOptions.of(getWmlPackage());
		}
		return compatibilityOptions;
	}

	public PropertyResolver getPropertyResolver() throws Docx4JException {
		return getWmlPackage().getMainDocumentPart().getPropertyResolver();
	}
	
    public int getNextEndnoteNumber() {
    	return ++endnoteNumberCounter;
    }

    public int getNextFootnoteNumber() {
    	return ++footnoteNumberCounter;
    }

	/** How many note bodies (footnote or endnote) the content being converted is inside */
	private int noteDepth = 0;

	/**
	 * A note's body (a footnote's at its reference, the endnotes at the end) is about to be converted: until
	 * {@link #exitNote()}, {@link #isInNote()}.  @since 17.3.8
	 */
	public void enterNote() {
		noteDepth++;
	}

	/** The note's body is done.  @since 17.3.8 */
	public void exitNote() {
		if (noteDepth > 0) noteDepth--;
	}

	/**
	 * Whether the content being converted is in a note's body.  A w:footnoteReference or w:endnoteReference there
	 * is written as nothing, as Word draws it (Word 16.0.20326, measured: no mark, no note, and no number used:
	 * the body's references are numbered as if it weren't there, and a note referenced only from a note is never
	 * drawn).  So a note's body is never converted inside another's, whatever the notes refer to.  @since 17.3.8
	 */
	public boolean isInNote() {
		return noteDepth > 0;
	}

    /** The number most recently issued by getNextFootnoteNumber: the number of the
     *  footnote whose content is being rendered (for w:footnoteRef).  @since 17.0.5 */
    public int getCurrentFootnoteNumber() {
    	return footnoteNumberCounter;
    }

	/** How many text boxes the content being converted is nested in (CR-012). */
	private int textBoxDepth = 0;

	/** The generator is about to convert a text box's content (VML or DrawingML). @since 17.2.0 */
	public void enterTextBox() {
		textBoxDepth++;
		enterStory(getNumberingStates().newStory()); // a text box numbers on its own (CR-014 P7)
	}

	/** ... and has finished with it. @since 17.2.0 */
	public void exitTextBox() {
		exitStory();
		textBoxDepth--;
	}

	private org.docx4j.model.listnumbering.NumberingStates numberingStates;
	private final java.util.ArrayDeque<org.docx4j.model.listnumbering.NumberingState> storyStack =
			new java.util.ArrayDeque<org.docx4j.model.listnumbering.NumberingState>();

	/**
	 * This conversion's list numbering counters, one state per story, so that the
	 * counters belong to the traversal (two conversions of one package at once do
	 * not interleave) and a header, footer, footnote, endnote or text box numbers
	 * from its own start (CR-014 phase 4).
	 *
	 * @since 17.2.0
	 */
	public org.docx4j.model.listnumbering.NumberingStates getNumberingStates() {
		if (numberingStates == null) numberingStates = new org.docx4j.model.listnumbering.NumberingStates();
		return numberingStates;
	}

	/**
	 * The numbering state for what is being converted now: the innermost story
	 * entered with {@link #enterStory} (a text box's), else the one for
	 * {@link #getCurrentPart()}.
	 *
	 * @since 17.2.0
	 */
	public org.docx4j.model.listnumbering.NumberingState getNumberingState() {
		return storyStack.isEmpty() ? getNumberingStates().forPart(getCurrentPart()) : storyStack.peek();
	}

	/** Number what follows in the given story, until {@link #exitStory()}: a text box,
	 *  or a footnote's content converted in place.  @since 17.2.0 */
	public void enterStory(org.docx4j.model.listnumbering.NumberingState story) {
		storyStack.push(story);
		// a story of its own has no table around it, whatever cell it is reached from
		// (a text box anchored in a cell, a footnote referenced from one: CR-030 T3, T8)
		if (tracksTableContext()) tableFrames.push(new TableFrame(null));
	}

	/** @since 17.2.0 */
	public void exitStory() {
		if (!storyStack.isEmpty()) storyStack.pop();
		if (tracksTableContext() && !tableFrames.isEmpty()) tableFrames.pop();
	}

	// ------------------------------------------------ the table context (CR-030 phase 3)

	/**
	 * Whether this conversion resolves each paragraph in a table cell in its
	 * {@link org.docx4j.model.table.CellContext}, which the visitor keeps here as it walks
	 * the tables.  False here: HTML resolves through the synthetic styles the preprocess
	 * writes, which are its CSS classes.  The FO visitor says true, and runs without that
	 * preprocess.  @since 17.3.1
	 */
	protected boolean tracksTableContext() {
		return false;
	}

	private static final class TableFrame {
		/** null: a story boundary (a text box, a note), where no table applies */
		final org.docx4j.model.table.TableContext table;
		org.docx4j.wml.Tr tr;
		org.docx4j.wml.Tc tc;
		TableFrame(org.docx4j.model.table.TableContext table) {
			this.table = table;
		}
	}

	private final java.util.ArrayDeque<TableFrame> tableFrames = new java.util.ArrayDeque<TableFrame>();
	private org.docx4j.model.table.CellContext cellContext = null;

	/** The visitor is about to convert a table's rows. @since 17.3.1 */
	public void enterTable(org.docx4j.wml.Tbl tbl) {
		if (!tracksTableContext()) return;
		try {
			tableFrames.push(new TableFrame(getPropertyResolver().tableContext(tbl)));
		} catch (Docx4JException e) {
			log.error(e.getMessage(), e);
			tableFrames.push(new TableFrame(null));
		}
	}

	/** ... and has finished with them. @since 17.3.1 */
	public void exitTable() {
		if (tracksTableContext() && !tableFrames.isEmpty()) tableFrames.pop();
	}

	/** @since 17.3.1 */
	public void enterRow(org.docx4j.wml.Tr tr) {
		TableFrame f = tableFrames.peek();
		if (f != null && f.table != null) {
			f.tr = tr;
			f.tc = null;
		}
	}

	/** @since 17.3.1 */
	public void exitRow() {
		TableFrame f = tableFrames.peek();
		if (f != null && f.table != null) {
			f.tr = null;
			f.tc = null;
		}
	}

	/** @since 17.3.1 */
	public void enterCell(org.docx4j.wml.Tc tc) {
		TableFrame f = tableFrames.peek();
		if (f != null && f.table != null) f.tc = tc;
	}

	/** @since 17.3.1 */
	public void exitCell() {
		TableFrame f = tableFrames.peek();
		if (f != null && f.table != null) f.tc = null;
	}

	/**
	 * The visitor is about to convert a paragraph: from now until {@link #exitParagraph},
	 * {@link #getCellContext()} is its context (null outside a table, in a text box or in a
	 * note).
	 * @return the context to restore on exit
	 * @since 17.3.1
	 */
	public org.docx4j.model.table.CellContext enterParagraph(org.docx4j.wml.P p) {
		org.docx4j.model.table.CellContext previous = cellContext;
		TableFrame f = tableFrames.peek();
		cellContext = (f == null || f.table == null || p.getParent() instanceof org.docx4j.wml.CTTxbxContent)
				? null : f.table.forParagraph(f.tr, f.tc, p.getPPr());
		return previous;
	}

	/** @since 17.3.1 */
	public void exitParagraph(org.docx4j.model.table.CellContext previous) {
		cellContext = previous;
	}

	/**
	 * The context of the paragraph being converted, for the resolver's overloads which take
	 * one: null outside a table, and always null where the conversion does not track tables
	 * (HTML; the FO XSLT pathway, whose synthetic styles carry the table's formatting).
	 * @since 17.3.1
	 */
	public org.docx4j.model.table.CellContext getCellContext() {
		return cellContext;
	}

	/** Whether the content being converted is inside a text box, whose paragraphs are laid
	 *  out where the box is anchored, not in the flow. @since 17.2.0 */
	private boolean linkRefused = false;

	/**
	 * A link target the output refused ({@link org.docx4j.convert.out.common.writer.LinkTargets#isSafe}
	 * false, CR-056): WARN once per document, naming the first; the rest at DEBUG.
	 * @since 17.3.5
	 */
	public void linkRefused(String target) {
		String message = org.docx4j.convert.out.common.writer.LinkTargets.refusedMessage(target);
		if (linkRefused) {
			log.debug(message);
		} else {
			linkRefused = true;
			log.warn(message);
		}
	}

	public boolean isInTextBox() {
		return textBoxDepth > 0;
	}

	// ------------------------------------------------ the guard's mark (CR-089 D1)

	/** Where the conversion was before an element: what {@link #reset} restores where the element's conversion
	 *  failed part-way, leaving a table, a text box, a story, a part or a field definition entered and not left. */
	public static class Mark {
		private final int textBoxDepth;
		private final int stories;
		private final int tableFrames;
		private final org.docx4j.wml.Tr tr;
		private final org.docx4j.wml.Tc tc;
		private final org.docx4j.model.table.CellContext cellContext;
		private final Part currentPart;
		private final int enclosingParts;
		private final PPr currentPPr;
		private final int complexFieldDefinitionLevel;
		protected Mark(AbstractWmlConversionContext c) {
			textBoxDepth = c.textBoxDepth;
			stories = c.storyStack.size();
			tableFrames = c.tableFrames.size();
			TableFrame f = c.tableFrames.peek();
			tr = f == null ? null : f.tr;
			tc = f == null ? null : f.tc;
			cellContext = c.cellContext;
			currentPart = c.currentPart;
			enclosingParts = c.enclosingParts.size();
			currentPPr = c.currentPPr;
			complexFieldDefinitionLevel = c.complexFieldDefinitionLevel;
		}
		protected void restore(AbstractWmlConversionContext c) {
			c.textBoxDepth = textBoxDepth;
			while (c.storyStack.size() > stories) c.storyStack.pop();
			while (c.tableFrames.size() > tableFrames) c.tableFrames.pop();
			TableFrame f = c.tableFrames.peek();
			if (f != null) {
				f.tr = tr;
				f.tc = tc;
			}
			c.cellContext = cellContext;
			c.currentPart = currentPart;
			while (c.enclosingParts.size() > enclosingParts) c.enclosingParts.remove(c.enclosingParts.size() - 1);
			c.currentPPr = currentPPr;
			c.complexFieldDefinitionLevel = complexFieldDefinitionLevel;
		}
	}

	/**
	 * Where the conversion is now, for the visitor's guard: an element whose conversion fails is written as nothing,
	 * and the conversion goes on from here ({@link #reset}).  Note numbers issued meanwhile stay issued, so the notes
	 * after keep their numbers.  An output whose context holds more such state extends {@link Mark}.
	 *
	 * @since 17.3.8 (CR-089 D1)
	 */
	public Mark mark() {
		return new Mark(this);
	}

	/** Back to where {@link #mark} was taken.  @since 17.3.8 */
	public void reset(Mark mark) {
		mark.restore(this);
	}

	public void setCurrentPart(Part currentPart) {
		this.currentPart = currentPart;
	}

	private final java.util.Map<Object, org.docx4j.model.shapes.VmlShapes.Index> vmlShapetypes
			= new java.util.IdentityHashMap<Object, org.docx4j.model.shapes.VmlShapes.Index>();

	/** The VML shapetypes of the parts this conversion has drawn VML WordArt from, by part root (CR-083 phase 4).
	 *  @since 17.3.7 */
	public java.util.Map<Object, org.docx4j.model.shapes.VmlShapes.Index> getVmlShapetypes() {
		return vmlShapetypes;
	}

	public Part getCurrentPart() {
		return currentPart;		
	}
	
	public void setCurrentPartMainDocument() {
		setCurrentPart(getWmlPackage().getMainDocumentPart());
	}

	/** The parts current before each {@link #enterPart}, innermost last */
	private final java.util.List<Part> enclosingParts = new java.util.ArrayList<Part>();

	/**
	 * Makes this part current while its content is converted, inside another's: a footnote's or an endnote's, whose
	 * relationships (its pictures, charts, diagrams, hyperlinks) are the notes part's, not the main document's.
	 * {@link #exitPart()} makes the one before current again. Until 17.3.7 the main document stayed current in a note,
	 * and a note's relationship ids were looked up in its relationships: a note's picture, chart or diagram was lost
	 * (or another part taken for it), and its hyperlinks went nowhere.
	 *
	 * @since 17.3.7
	 */
	public void enterPart(Part part) {
		enclosingParts.add(currentPart);
		setCurrentPart(part);
	}

	/** Makes the part current before the last {@link #enterPart} current again.  @since 17.3.7 */
	public void exitPart() {
		if (enclosingParts.isEmpty()) return;
		setCurrentPart(enclosingParts.remove(enclosingParts.size() - 1));
	}
	
	public ConversionSectionWrappers getSections() {
		return conversionSectionWrappers;
	}

	public StyleTree getStyleTree() {
		return styleTree;
	}
	
	/**
	 * @return the runFontSelector
	 */
	public RunFontSelector getRunFontSelector() {
		return runFontSelector;
	}

	private PPr currentPPr = null;

	/**
	 * The direct pPr of the w:p currently being converted, or null.
	 *
	 * This is set immediately before a Writer is invoked, and cleared afterwards;
	 * it is not maintained for the conversion generally.  It is here for the sake
	 * of writers which generate content of their own (fields), where the font has
	 * to be resolved without a w:t to hang it off, and the containing paragraph
	 * isn't otherwise reachable (the field is unmarshalled on its own).
	 *
	 * @since 17.0.3
	 */
	public PPr getCurrentPPr() {
		return currentPPr;
	}

	/**
	 * @see #getCurrentPPr()
	 * @since 17.0.3
	 */
	public void setCurrentPPr(PPr currentPPr) {
		this.currentPPr = currentPPr;
	}

	private org.w3c.dom.Node currentSourceNode = null;

	/**
	 * In the XSLT pathway, the source node a Writer is converting, or null.
	 *
	 * Set immediately before a Writer is invoked from a stylesheet, and cleared
	 * afterwards.  The writer is given that node unmarshalled on its own, so its JAXB
	 * parent pointers lead nowhere; this is where it can ask what the node sits in (the
	 * table writer: whether a w:tbl is in the body, a cell or a text box).  Null in the
	 * visitor pathway, whose objects keep their parents.
	 *
	 * @since 17.3.3
	 */
	public org.w3c.dom.Node getCurrentSourceNode() {
		return currentSourceNode;
	}

	/**
	 * @see #getCurrentSourceNode()
	 * @since 17.3.3
	 */
	public void setCurrentSourceNode(org.w3c.dom.Node currentSourceNode) {
		this.currentSourceNode = currentSourceNode;
	}

	@Override
	public void handleHyperlink(ConversionHyperlinkHandler.Model model) throws Docx4JException {
		getHyperlinkHandler().handleHyperlink(model, getOpcPackage(), getCurrentPart());
	}
	
	public void updateComplexFieldDefinition(STFldCharType fieldCharType) {
		//If the level == 1 then separate or end will reduce the level
		//If the level > 1 then only end will reduce the level
		//The level won't go below 0
		if (fieldCharType == STFldCharType.BEGIN) {
			complexFieldDefinitionLevel++;
		}
		else if (fieldCharType == STFldCharType.SEPARATE) {
			if (complexFieldDefinitionLevel == 1) complexFieldDefinitionLevel--; 
		}
		else if (fieldCharType == STFldCharType.END) {
			if (complexFieldDefinitionLevel > 0) complexFieldDefinitionLevel--;
		}
	}
	
	/** Returns true, if it is inside of the outmost any complex field 
	 *  definition (i.e. between the BEGIN and SEPARATE).
	 * 
	 * @return
	 */
	public boolean isInComplexFieldDefinition() {
		return (complexFieldDefinitionLevel > 0);
	}
}
