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

import java.util.ArrayList;
import java.util.List;

import jakarta.xml.bind.JAXBElement;
import javax.xml.namespace.QName;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.docx4j.TraversalUtil;
import org.docx4j.jaxb.McMode;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.model.fields.FieldContext;
import org.docx4j.model.fields.FieldEvaluators;
import org.docx4j.model.fields.FieldInstruction;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.utils.TraversalUtilVisitor;
import org.docx4j.wml.CTFFDDList;
import org.docx4j.wml.CTFFData;
import org.docx4j.wml.CTFFTextInput;
import org.docx4j.wml.CTSimpleField;
import org.docx4j.wml.FldChar;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.STFldCharType;
import org.docx4j.wml.Text;

/** This class is something like the opposite to the FieldsPreprocessor. It will 
 *  combine complex fields to simple fields. If there are nested fields, then it 
 *  will try to combine the inner fields without touching the outer ones. 
 * 
 */
public class FieldsCombiner {
	
	private static Logger log = LoggerFactory.getLogger(FieldsCombiner.class);		
	
	protected static final CombineVisitor COMBINE_VISITOR = new CombineVisitor();
	
	/**
	 * The header and footer parts the main document relates to, combined by a visitor in header and footer mode
	 * ({@link CombineVisitor#CombineVisitor(WordprocessingMLPackage, boolean)}).
	 *
	 * @since 17.3.9 (CR-099 phase 3)
	 */
	static void combineHeadersAndFooters(WordprocessingMLPackage wmlPackage) {
		if (wmlPackage == null || wmlPackage.getMainDocumentPart() == null
				|| wmlPackage.getMainDocumentPart().getRelationshipsPart() == null) {
			return;
		}
		org.docx4j.openpackaging.parts.relationships.RelationshipsPart rels = wmlPackage.getMainDocumentPart().getRelationshipsPart();
		CombineVisitor visitor = new CombineVisitor(wmlPackage, true);
		for (org.docx4j.relationships.Relationship r : rels.getRelationships().getRelationship()) {
			org.docx4j.openpackaging.parts.Part part = rels.getPart(r);
			Object root = null;
			if (part instanceof org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart) {
				root = ((org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart) part).getJaxbElement();
			} else if (part instanceof org.docx4j.openpackaging.parts.WordprocessingML.FooterPart) {
				root = ((org.docx4j.openpackaging.parts.WordprocessingML.FooterPart) part).getJaxbElement();
			}
			if (root == null) continue;
			try {
				TraversalUtil.visit(root, visitor);
			} catch (RuntimeException e) {
				// the package-wide pass combines it as any other part
				log.warn("Header or footer " + part.getPartName().getName() + " not combined first: " + e.getMessage());
			}
		}
	}

	/** Combine complex fields to w:fldSimple
	 * 
	 */
	public static void process(WordprocessingMLPackage wmlPackage) {
		log.info("starting");
		// before combining: a legacy form field's result is not in the document at all,
		// it is in the w:ffData of its begin, so it has to be written out as a result
		// run while the begin/separate/end structure is still there
		expandFormFieldResults(wmlPackage);
		// before combining: the operands of a resultless IF are themselves fields, and
		// combining them first would turn them into live fldSimples we then paint
		removeResultlessIfFields(wmlPackage);
		// headers and footers first, where Word evaluates the fields on every page (CR-099): their nested fields of the
		// kinds evaluated there fold in evaluated, and a field over the page or the page count is locked, so that the
		// writer keeps its stored result; the pass after leaves a w:fldSimple as it is.  @since 17.3.9
		combineHeadersAndFooters(wmlPackage);
		// CR-021: ALL - rewrites the exporter's copy, so fields combine in every branch
		TraversalUtil.visit(wmlPackage, false, new CombineVisitor(wmlPackage), McMode.ALL);
		
		if (log.isDebugEnabled()) {
			log.debug(XmlUtils.marshaltoString(wmlPackage.getMainDocumentPart().getJaxbElement(), 
					true, true));
		}
		
	}
	
	// -------------------------------------------------- legacy (w:ffData) form fields

	/**
	 * A legacy form field - <code>FORMDROPDOWN</code>, <code>FORMTEXT</code>,
	 * <code>FORMCHECKBOX</code> - keeps its state in the <code>w:ffData</code> of its
	 * <code>w:fldChar w:fldCharType="begin"</code>, and Word paints that state, not the
	 * field result: for a drop-down the <code>w:listEntry</code> the
	 * <code>w:ddList/w:result</code> index selects (0 where there is no
	 * <code>w:result</code>, ECMA-376 17.16.20), for a text field its
	 * <code>w:textInput/w:default</code> where nothing has been typed into it.  Neither
	 * FO pathway nor HTML reads <code>w:ffData</code> at all, and both emit nothing for
	 * a <code>w:fldChar</code>, so a drop-down came out as the empty
	 * <code>fo:inline</code> of its bookmark.
	 *
	 * <p>Measured against Word 365: a drop-down offering four honorifics, with no
	 * <code>w:result</code> and whose <code>separate</code> is immediately followed by
	 * its <code>end</code>, is painted by Word as the first of them - its line runs
	 * 297.7..413.6 where ours began at 302.7 and ended at 378.3, the whole entry
	 * missing.</p>
	 *
	 * <p>Where the field has no <code>separate</code> at all one is synthesised, since
	 * ECMA-376 17.16.18 puts the field result between the separate and the end and
	 * {@link CombineVisitor} will not combine a field without one.  A field which
	 * already paints something between its separate and its end keeps what it has: that
	 * is the value the user typed, and Word paints it over the default.</p>
	 *
	 * <p><strong>A checkbox is left alone here.</strong>  Word does not draw it with a
	 * glyph: measured over the goldens of the 15 documents of three corpora which hold
	 * one, every <code>FORMCHECKBOX</code> in Word's own PDF is a <em>stroked square
	 * path</em>, and the PDF's text layer has nothing at all where it sits.  Writing a
	 * <code>&#x2610;</code> would put a character on the line that Word's line does not
	 * have.  In PDF output {@link FormCheckBoxes} draws it instead (since 17.3.6); in HTML
	 * it stays as it was.</p>
	 *
	 * <p>Set <code>docx4j.convert.out.fields.formFieldResults</code> to false to keep
	 * the old behaviour.</p>
	 *
	 * @since 17.1.0
	 */
	static void expandFormFieldResults(WordprocessingMLPackage wmlPackage) {
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fields.formFieldResults", true)) return;
		try {
			// CR-021: ALL - rewrites the exporter's copy
			TraversalUtil.visit(wmlPackage, false, new FormFieldVisitor(), McMode.ALL);
		} catch (RuntimeException e) {
			log.warn("Couldn't expand a form field result: " + e.getMessage(), e);
		}
	}

	private static class FormFieldVisitor extends TraversalUtilVisitor<P> {
		@Override
		public void apply(P element) {
			expandFormFieldResults(element.getContent());
		}
	}

	static void expandFormFieldResults(List<Object> pContent) {

		if (pContent == null) return;
		// the begin's w:fldChar may share a run with the instruction (see
		// normaliseFieldRuns), and the separate we insert has to be a run of its own
		CombineVisitor.normaliseFieldRuns(pContent);

		for (int i = 0; i < pContent.size(); i++) {
			Object item = XmlUtils.unwrap(pContent.get(i));
			if (!(item instanceof R)) continue;
			R begin = (R)item;
			CTFFData ffData = ffDataOfBegin(begin);
			if (ffData == null) continue;
			String result = formFieldResult(ffData);

			int level = 0, sep = -1, end = -1;
			for (int j = i; j < pContent.size() && end < 0; j++) {
				Object o = XmlUtils.unwrap(pContent.get(j));
				if (!(o instanceof R)) continue;
				STFldCharType t = fldCharTypeOf((R)o);
				if (t == null) continue;
				if (STFldCharType.BEGIN.equals(t)) level++;
				else if (STFldCharType.SEPARATE.equals(t)) { if (level == 1) sep = j; }
				else if (STFldCharType.END.equals(t)) { if (--level == 0) end = j; }
			}
			if (end < 0) continue;			// unbalanced; leave it alone
			if (result == null || (sep >= 0 && paintsSomething(pContent, sep + 1, end))) {
				i = end;
				continue;
			}

			R resultRun = Context.getWmlObjectFactory().createR();
			if (begin.getRPr() != null) resultRun.setRPr(XmlUtils.deepCopy(begin.getRPr()));
			resultRun.setParent(begin.getParent());
			Text t = Context.getWmlObjectFactory().createText();
			t.setValue(result);
			t.setSpace("preserve");
			resultRun.getContent().add(t);

			if (sep < 0) {
				R sepRun = Context.getWmlObjectFactory().createR();
				if (begin.getRPr() != null) sepRun.setRPr(XmlUtils.deepCopy(begin.getRPr()));
				sepRun.setParent(begin.getParent());
				FldChar separate = Context.getWmlObjectFactory().createFldChar();
				separate.setFldCharType(STFldCharType.SEPARATE);
				sepRun.getContent().add(separate);
				pContent.add(end, sepRun);
				pContent.add(end + 1, resultRun);
				i = end + 2;
			} else {
				pContent.add(sep + 1, resultRun);
				i = end + 1;
			}
		}
	}

	/** The w:ffData of a run which begins a complex field, or null. */
	private static CTFFData ffDataOfBegin(R run) {
		for (Object c : run.getContent()) {
			Object u = XmlUtils.unwrap(c);
			if (u instanceof FldChar) {
				FldChar fc = (FldChar)u;
				return STFldCharType.BEGIN.equals(fc.getFldCharType()) ? fc.getFfData() : null;
			}
		}
		return null;
	}

	private static STFldCharType fldCharTypeOf(R run) {
		for (Object c : run.getContent()) {
			Object u = XmlUtils.unwrap(c);
			if (u instanceof FldChar) return ((FldChar)u).getFldCharType();
		}
		return null;
	}

	/** What Word paints for this form field, or null where it paints nothing of its own
	 *  (a checkbox, or a text field with no default). */
	private static String formFieldResult(CTFFData ffData) {
		if (ffData.getNameOrEnabledOrCalcOnExit() == null) return null;
		for (JAXBElement<?> e : ffData.getNameOrEnabledOrCalcOnExit()) {
			Object v = (e == null ? null : e.getValue());
			if (v instanceof CTFFDDList) {
				CTFFDDList dd = (CTFFDDList)v;
				List<CTFFDDList.ListEntry> entries = dd.getListEntry();
				if (entries == null || entries.isEmpty()) return null;
				int idx = 0;
				if (dd.getResult() != null && dd.getResult().getVal() != null) {
					idx = dd.getResult().getVal().intValue();
				}
				if (idx < 0 || idx >= entries.size()) idx = 0;
				return entries.get(idx).getVal();
			} else if (v instanceof CTFFTextInput) {
				CTFFTextInput ti = (CTFFTextInput)v;
				return (ti.getDefault() == null ? null : ti.getDefault().getVal());
			}
		}
		return null;
	}

	/** Whether the field result already holds something Word would paint. */
	private static boolean paintsSomething(List<Object> pContent, int from, int to) {
		for (int i = from; i < to && i < pContent.size(); i++) {
			Object u = XmlUtils.unwrap(pContent.get(i));
			if (!(u instanceof R)) return true;	// a hyperlink, an SDT, a picture ...
			for (Object c : ((R)u).getContent()) {
				Object x = XmlUtils.unwrap(c);
				if (x instanceof FldChar) continue;
				if (c instanceof JAXBElement && INSTR_TEXT_QNAME.equals(((JAXBElement)c).getName())) continue;
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------ a resultless IF field

	/**
	 * A complex field with no <code>w:fldChar w:fldCharType="separate"</code> has no
	 * result (ECMA-376 17.16.18: the field result is what lies between the separate and
	 * the end), so Word paints nothing for it - everything from the begin to the end is
	 * field instruction.  For an <code>IF</code> field that is how Word writes a
	 * conditional block of a footer: {@code IF { PAGE } = { NUMPAGES } "…" ""}, with the
	 * true branch - which may be a whole table - sitting in <code>w:instrText</code>.
	 *
	 * <p>We kept the structure, so the operands' own <code>PAGE</code> and
	 * <code>NUMPAGES</code> fields (which do have a separate, so FieldsCombiner turns
	 * them into live fields) were painted, and the true branch's table reserved its
	 * height.  Measured against Word 365 on an 8-page document whose footer is exactly
	 * that: Word's footer is the page number alone ("1/8" at y=811.2), ours had a stray
	 * "19" at y=724.4 and a <code>region-after extent="112.251pt"</code> against Word's
	 * ~47 - <strong>65pt of body lost on every page</strong>, which is the 6 missing
	 * lines and the 9th page.</p>
	 *
	 * <p>Restricted to <code>IF</code> deliberately.  Measured over 435 corpus
	 * documents, a field with no separate is most often <code>PAGE</code> (24
	 * occurrences in 21 documents), <code>FORMCHECKBOX</code>, <code>MERGEFIELD</code>
	 * or <code>XE</code> - all of which we do render, and Word renders too once it
	 * updates the field on print.  Only <code>IF</code> carries its branches in the
	 * instruction, so only <code>IF</code> loses content by being kept (10 occurrences
	 * in 3 documents).  An <code>IF</code> that <em>does</em> have a separate keeps
	 * its cached result, which is what Word shows.</p>
	 *
	 * <p>The condition itself is not evaluated, and does not need to be: the branch
	 * Word chooses on all but the last page of these documents is the empty one, and
	 * neither branch can be painted conditionally anyway - FOP resolves
	 * <code>fo:page-number</code> at layout time, long after the FO is written, so an
	 * IF whose operand is <code>PAGE</code> cannot be decided per page.  Recorded as a
	 * limitation in word-layout-rules.md &#xa7;10.</p>
	 *
	 * <p>Set <code>docx4j.convert.out.fields.dropResultlessIf</code> to false to keep
	 * the old behaviour.</p>
	 *
	 * @since 17.1.0
	 */
	static void removeResultlessIfFields(WordprocessingMLPackage wmlPackage) {
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fields.dropResultlessIf", true)) return;
		BlockListCollector collector = new BlockListCollector();
		// CR-021: ALL - rewrites the exporter's copy
		TraversalUtil.visit(wmlPackage, false, collector, McMode.ALL);
		for (List<Object> blocks : collector.lists) {
			try {
				removeResultlessIfFields(blocks);
			} catch (RuntimeException e) {
				log.warn("Couldn't drop a resultless IF field: " + e.getMessage(), e);
			}
		}
	}

	/** Every distinct block-level content list holding a w:p, in document order.  A
	 *  field's begin and end are commonly in different paragraphs of the same list
	 *  (with the branch's table between them), so the unit of work is the list. */
	private static class BlockListCollector extends TraversalUtilVisitor<P> {
		final List<List<Object>> lists = new ArrayList<List<Object>>();
		private final java.util.Set<List<Object>> seen =
				java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<List<Object>, Boolean>());

		@Override
		public void apply(P element, Object parent, List<Object> siblings) {
			if (siblings != null && seen.add(siblings)) lists.add(siblings);
		}
	}

	/** One open complex field. */
	private static class OpenField {
		int blockIdx, runIdx;
		boolean hasSeparate;
		boolean pureBeginRun;
		/** A nested field no evaluator knows (PAGE, NUMPAGES): the outer IF cannot be decided before layout. */
		boolean undecidable;
		final StringBuilder instr = new StringBuilder(64);
	}

	static void removeResultlessIfFields(List<Object> blocks) {

		List<int[]> spans = new ArrayList<int[]>(); // beginBlock, beginRun, endBlock, endRun
		java.util.Deque<OpenField> stack = new java.util.ArrayDeque<OpenField>();

		for (int b = 0; b < blocks.size(); b++) {
			Object block = XmlUtils.unwrap(blocks.get(b));
			if (!(block instanceof P)) {
				// a table, or an SDT: it can only ever be *between* a begin and an end,
				// and then the whole block goes, so its insides need no index
				continue;
			}
			List<Object> content = ((P)block).getContent();
			for (int r = 0; r < content.size(); r++) {
				Object item = XmlUtils.unwrap(content.get(r));
				if (!(item instanceof R)) {
					// a fldChar inside a hyperlink or a run-level SDT would not be
					// addressable by (block, run), so leave the whole list alone
					if (containsFldChar(content.get(r))) return;
					continue;
				}
				R run = (R)item;
				boolean pure = isFieldOnlyRun(run);
				for (Object c : run.getContent()) {
					Object u = XmlUtils.unwrap(c);
					if (u instanceof FldChar) {
						STFldCharType type = ((FldChar)u).getFldCharType();
						if (STFldCharType.BEGIN.equals(type)) {
							OpenField f = new OpenField();
							f.blockIdx = b;
							f.runIdx = r;
							f.pureBeginRun = pure;
							stack.push(f);
						} else if (STFldCharType.SEPARATE.equals(type)) {
							if (!stack.isEmpty()) stack.peek().hasSeparate = true;
						} else if (STFldCharType.END.equals(type)) {
							if (stack.isEmpty()) continue;
							OpenField f = stack.pop();
							if (!stack.isEmpty()) {
								// a nested field: the outer can be decided only if every nested one can be evaluated (CR-067)
								String name = FieldInstruction.parse(f.instr.toString()).getName();
								if (f.undecidable || name == null || !FieldEvaluators.has(name)) stack.peek().undecidable = true;
							}
							if (stack.isEmpty() && !f.hasSeparate && f.pureBeginRun && pure
									&& isIfField(f.instr) && f.undecidable) {
								spans.add(new int[] { f.blockIdx, f.runIdx, b, r });
							}
						}
					} else if (c instanceof JAXBElement
							&& INSTR_TEXT_QNAME.equals(((JAXBElement)c).getName())) {
						if (!stack.isEmpty() && !stack.peek().hasSeparate) {
							Object v = ((JAXBElement)c).getValue();
							if (v instanceof Text && ((Text)v).getValue() != null) {
								stack.peek().instr.append(((Text)v).getValue());
							}
						}
					}
				}
			}
		}

		for (int i = spans.size() - 1; i >= 0; i--) {
			int[] s = spans.get(i);
			int beginBlock = s[0], beginRun = s[1], endBlock = s[2], endRun = s[3];
			if (beginBlock == endBlock) {
				List<Object> content = ((P)XmlUtils.unwrap(blocks.get(beginBlock))).getContent();
				content.subList(beginRun, Math.min(endRun + 1, content.size())).clear();
			} else {
				List<Object> endContent = ((P)XmlUtils.unwrap(blocks.get(endBlock))).getContent();
				endContent.subList(0, Math.min(endRun + 1, endContent.size())).clear();
				if (endBlock > beginBlock + 1) {
					blocks.subList(beginBlock + 1, endBlock).clear();
				}
				List<Object> beginContent = ((P)XmlUtils.unwrap(blocks.get(beginBlock))).getContent();
				beginContent.subList(beginRun, beginContent.size()).clear();
			}
		}
	}

	/** The first token of the instruction is IF. */
	private static boolean isIfField(StringBuilder instr) {
		String s = instr.toString().trim();
		int sp = 0;
		while (sp < s.length() && !Character.isWhitespace(s.charAt(sp))) sp++;
		return "IF".equalsIgnoreCase(s.substring(0, sp));
	}

	/** A run holding nothing but w:fldChar and w:instrText - so deleting the whole run
	 *  loses no painted content. */
	private static boolean isFieldOnlyRun(R run) {
		for (Object c : run.getContent()) {
			if (XmlUtils.unwrap(c) instanceof FldChar) continue;
			if (c instanceof JAXBElement && INSTR_TEXT_QNAME.equals(((JAXBElement)c).getName())) continue;
			return false;
		}
		return true;
	}

	/** Whether this paragraph child holds a w:fldChar somewhere inside it - a field
	 *  begun inside a hyperlink or a run-level SDT, which (block, run) cannot address. */
	private static boolean containsFldChar(Object o) {
		Object u = XmlUtils.unwrap(o);
		if (u instanceof FldChar) return true;
		if (u instanceof org.docx4j.wml.SdtElement) {
			org.docx4j.wml.SdtElement sdt = (org.docx4j.wml.SdtElement)u;
			return sdt.getSdtContent() != null && containsFldChar(sdt.getSdtContent());
		}
		if (u instanceof org.docx4j.wml.ContentAccessor) {
			for (Object c : ((org.docx4j.wml.ContentAccessor)u).getContent()) {
				if (containsFldChar(c)) return true;
			}
		}
		return false;
	}

	private final static QName INSTR_TEXT_QNAME =
			new QName(Namespaces.NS_WORD12, "instrText");

	protected static class CombineVisitor extends TraversalUtilVisitor<P> {

		/** The context a nested field with no stored result is evaluated against (CR-067); null evaluates none. */
		private final FieldContext context;

		/** Header and footer mode (CR-099): see {@link #CombineVisitor(WordprocessingMLPackage, boolean)} */
		private final boolean headerFooter;

		public CombineVisitor() {
			this(null);
		}

		/** @since 17.3.5 (CR-067): nested fields fold into their outer field's instruction, evaluated against the package where they store no result */
		public CombineVisitor(WordprocessingMLPackage pkg) {
			this(pkg, false);
		}

		/**
		 * In header and footer mode (a header's or footer's paragraphs), as Word evaluates the fields there on every
		 * page: a nested DOCPROPERTY, TITLE, {@code =} or IF folds in evaluated, not as stored, where docx4j can
		 * evaluate it; and an outer field with a nested field docx4j can't evaluate before layout (PAGE, NUMPAGES,
		 * SECTIONPAGES) is locked ({@code w:fldLock}), so that the writer keeps its stored result (CR-099 D4, D5). A
		 * begin's own {@code w:fldLock} is carried too.
		 *
		 * @since 17.3.9 (CR-099 phase 3)
		 */
		public CombineVisitor(WordprocessingMLPackage pkg, boolean headerFooter) {
			this.context = pkg == null ? null : FieldContext.of(pkg).readBookmarks();
			this.headerFooter = headerFooter;
		}

		/** The nested fields header and footer mode folds in evaluated (CR-099 D2). */
		private static final java.util.Set<String> EVALUATED_NESTED = java.util.Collections.unmodifiableSet(
				new java.util.HashSet<String>(java.util.Arrays.asList("DOCPROPERTY", "TITLE", "=", "IF")));

		/** One open complex field: its instruction so far, its result runs, and whether its separate was seen. */
		private static final class Frame {
			final StringBuilder instr = new StringBuilder(128);
			final List<Object> result = new ArrayList<Object>(2);
			boolean separated;
			/** The begin {@code w:fldChar}'s {@code w:dirty}: carried to the {@code w:fldSimple} (CR-089 phase 10) */
			boolean dirty;
			/** Header and footer mode: the begin's {@code w:fldLock}, or a nested field known only after layout (CR-099) */
			boolean locked;
		}

	    private final static QName _RInstrText_QNAME = 
	    		new QName(Namespaces.NS_WORD12, "instrText");

	    


		@Override
		public void apply(P element) {
			normaliseFieldRuns(element.getContent());
			processContent(element.getContent());
		}

		/**
		 * Word often writes a whole field header in one run -
		 * {@code <w:r><w:fldChar begin/><w:instrText> PAGE </w:instrText><w:fldChar separate/></w:r>}
		 * - and the state machine below looks at one {@code w:fldChar} per run
		 * ({@link #getFldCharType}), so it saw the BEGIN, never the SEPARATE, and the
		 * field was never combined into a {@code w:fldSimple}.  The runs were then
		 * emitted as the field's cached result: measured, a 76-page document printed
		 * "Página 73 de 76" on every page where Word prints 2 ... 76, and the FO held no
		 * {@code fo:page-number} at all.  Splitting such a run into one run per item,
		 * each keeping the run properties, renders identically and lets the state
		 * machine see the field.
		 *
		 * @since 17.1.0
		 */
		static void normaliseFieldRuns(List<Object> pContent) {

			if (pContent==null) return;
			for (int i=0; i<pContent.size(); i++) {
				if (!(pContent.get(i) instanceof R)) continue;
				R r = (R)pContent.get(i);
				List<Object> rContent = r.getContent();
				if (rContent==null || rContent.size()<2) continue;
				boolean fieldPart = false;
				for (Object c : rContent) {
					Object u = XmlUtils.unwrap(c);
					if (u instanceof FldChar
							|| (c instanceof JAXBElement
								&& _RInstrText_QNAME.equals(((JAXBElement)c).getName()))) {
						fieldPart = true;
						break;
					}
				}
				if (!fieldPart) continue;

				List<Object> split = new ArrayList<Object>(rContent.size());
				for (Object c : rContent) {
					R n = Context.getWmlObjectFactory().createR();
					if (r.getRPr()!=null) n.setRPr(XmlUtils.deepCopy(r.getRPr()));
					n.setParent(r.getParent());
					n.getContent().add(c);
					split.add(n);
				}
				pContent.remove(i);
				pContent.addAll(i, split);
				i += split.size() - 1;
			}
		}

		/**
		 * The field types worth combining even when the document stores no result for
		 * them at all, because their result is computed from the layout rather than
		 * read from the file.
		 *
		 * <p>A field with nothing between its {@code separate} and its {@code end} was
		 * dropped whole - instruction, result and all - and the line lost the value
		 * Word paints there.  Measured on a corpus document whose table of contents is
		 * 23 {@code PAGEREF _Toc... \h} fields with an empty cached result: Word prints
		 * every page number, we printed none, the dot leader simply ran on to the margin
		 * (21 of that document's 55 unmatched lines; CR-001 ledger4 cause M60).  The
		 * empty {@code w:fldSimple} the comment above warns about is one whose result
		 * <em>stays</em> empty - an {@code XE} index entry, a bookmark-only field - and
		 * those are untouched.
		 *
		 * @since 17.2.0
		 */
		private static final java.util.Set<String> COMPUTED_WITHOUT_RESULT =
				java.util.Collections.unmodifiableSet(new java.util.HashSet<String>(
						java.util.Arrays.asList("PAGEREF", "PAGE", "NUMPAGES", "SECTIONPAGES")));

		/** Whether this instruction names a field whose result we compute.
		 *  @see #COMPUTED_WITHOUT_RESULT */
		static boolean computedWithoutResult(CharSequence instrText) {
			if (instrText == null) return false;
			int i = 0, n = instrText.length();
			while (i < n && Character.isWhitespace(instrText.charAt(i))) i++;
			int start = i;
			while (i < n && !Character.isWhitespace(instrText.charAt(i))) i++;
			return i > start && COMPUTED_WITHOUT_RESULT.contains(
					instrText.subSequence(start, i).toString().toUpperCase(java.util.Locale.ROOT));
		}

		/**
		 * Combines each outermost complex field of the paragraph into one {@code w:fldSimple}: its instruction, with a
		 * nested field folded in as one operand (its stored result, else its evaluated one; CR-067 D4, the updater's
		 * and the text model's rule), and its result runs. A field with a separate and an empty result stores that
		 * empty result, and is combined only where the renderer computes it ({@link #COMPUTED_WITHOUT_RESULT}); a field
		 * with no separate at all stores no result, and is combined where the evaluator knows it, so that the writer
		 * evaluates it (CR-067 D3, D32, D35); any other is left as it is. Before 17.3.5 a nested field was combined on
		 * its own and painted beside the outer's result.
		 */
		protected void processContent(List<Object> pContent) {
			if (pContent == null || pContent.isEmpty()) return;
			List<Object> pResult = new ArrayList<Object>(pContent.size());
			boolean haveChanges = false;
			int markIdx = 0;
			java.util.Deque<Frame> outer = new java.util.ArrayDeque<Frame>();
			Frame frame = null; // the innermost open field, null outside any
			for (int i = 0; i < pContent.size(); i++) {
				Object item = pContent.get(i);
				if (item instanceof R) {
					STFldCharType fldCharType = getFldCharType((R) item);
					if (fldCharType != null) {
						if (STFldCharType.BEGIN.equals(fldCharType)) {
							if (frame == null) {
								if (markIdx < i) copyItems(pContent, markIdx, i, pResult);
								markIdx = i;
							} else {
								outer.push(frame);
							}
							frame = new Frame();
							frame.dirty = isDirty((R) item);
							if (headerFooter) frame.locked = isLocked((R) item);
						} else if (STFldCharType.SEPARATE.equals(fldCharType)) {
							if (frame != null) frame.separated = true;
						} else if (STFldCharType.END.equals(fldCharType)) {
							if (frame == null) continue; // an end with no begin: carried as it is
							if (outer.isEmpty()) {
								//Having empty (eg. XE) fldSimple causes interesting effects to the
								//layout in word - for the conversion process it probably makes sense,
								//but if you try to open the resulting document in word it's pure chaos.
								// a field with a separate and nothing after it stores an empty result, which is what Word
								// paints (CR-067 D35, measured: Word's PDF of a template whose 155 KEYWORDS markers are such
								// fields paints none of them); only a field with no separate at all stores no result (D3, D32)
								if (frame.instr.length() > 0
										&& (!frame.result.isEmpty() || computedWithoutResult(frame.instr)
												|| (!frame.separated && evaluable(frame.instr)))) {
									Object simple = createFldSimple(frame.instr.toString(), frame.result);
									if (frame.dirty) ((CTSimpleField) simple).setDirty(Boolean.TRUE);
									if (frame.locked) ((CTSimpleField) simple).setFldLock(Boolean.TRUE);
									pResult.add(simple);
									haveChanges = true;
									markIdx = i + 1;
								}
								frame = null;
							} else {
								// a nested field: in the outer's instruction it is one operand; in its result, its runs
								Frame inner = frame;
								frame = outer.pop();
								if (frame.separated) frame.result.addAll(inner.result);
								else {
									frame.instr.append(FieldContext.asOperand(operandOf(inner)));
									if (headerFooter && (inner.locked || !evaluable(inner.instr) || keptStored(inner.instr))) frame.locked = true;
								}
							}
						}
					} else if (frame != null) {
						if (frame.separated) {
							frame.result.add(item);
						} else {
							String t = getInstrText((R) item);
							if (t != null) frame.instr.append(t);
						}
					}
				} else if (item instanceof JAXBElement && ((JAXBElement) item).getValue() instanceof CTSimpleField) {
					if (frame == null) {
						if (markIdx < i) copyItems(pContent, markIdx, i, pResult);
						pResult.add(item);
						markIdx = i + 1;
					} else if (frame.separated) {
						frame.result.add(item);
					} else {
						CTSimpleField nested = (CTSimpleField) ((JAXBElement) item).getValue();
						Frame inner = new Frame();
						inner.instr.append(nested.getInstr() == null ? "" : nested.getInstr());
						inner.result.addAll(nested.getContent());
						frame.instr.append(FieldContext.asOperand(operandOf(inner)));
						if (headerFooter && (nested.isFldLock() || !evaluable(inner.instr) || keptStored(inner.instr))) frame.locked = true;
					}
				} else if (item instanceof JAXBElement && ((JAXBElement) item).getValue() instanceof P.Hyperlink) {
					processContent(((P.Hyperlink) ((JAXBElement) item).getValue()).getContent());
				}
			}
			if (haveChanges) {
				if (markIdx < pContent.size()) copyItems(pContent, markIdx, pContent.size(), pResult);
				pContent.clear();
				pContent.addAll(pResult);
			}
		}

		/**
		 * Header and footer mode: whether a nested field is a DOCPROPERTY that keeps its stored result there (a date, a
		 * live statistic: {@code AbstractFldSimpleWriter#storedInHeaderFooter}). Its outer field is then locked too: Word
		 * computes the outer from a value docx4j can't write as Word does, and Word stores a nested result as
		 * {@code w:instrText}, so the nested field's stored text isn't to hand (ndb 5fbd8a7228's footer, an IF over
		 * {@code DOCPROPERTY RegisteredDate}, printed the date as stored, ISO 8601, on gate x679).
		 *
		 * @since 17.3.9 (CR-099 phase 3)
		 */
		private boolean keptStored(CharSequence instr) {
			return org.docx4j.convert.out.common.writer.AbstractFldSimpleWriter.storedInHeaderFooter(
					FieldInstruction.parse(instr.toString()), context);
		}

		/** Whether the evaluator knows the field the instruction names (one with no separate is then combined for it). */
		private static boolean evaluable(CharSequence instr) {
			String name = FieldInstruction.parse(instr.toString()).getName();
			return name != null && FieldEvaluators.has(name);
		}

		/**
		 * A nested field's value as an operand: its stored result's text, else its evaluated result, else nothing. In
		 * header and footer mode a nested DOCPROPERTY, TITLE, {@code =} or IF is evaluated first, its stored result the
		 * fallback, as Word evaluates it there on every page (CR-099).
		 */
		private String operandOf(Frame inner) {
			String text = textOf(inner.result);
			if (headerFooter && context != null && !inner.locked) {
				String name = FieldInstruction.parse(inner.instr.toString()).getName();
				if (name != null && EVALUATED_NESTED.contains(name)) {
					try {
						FieldInstruction instruction = FieldInstruction.parse(inner.instr.toString());
						// a live statistic or a date property keeps its stored text, as at the top level
						if (!org.docx4j.convert.out.common.writer.AbstractFldSimpleWriter.storedInHeaderFooter(instruction, context)) {
							String value = FieldEvaluators.evaluate(instruction, context);
							if (value != null) return value;
						}
					} catch (Exception e) {
						log.debug("A nested field could not be evaluated: " + inner.instr + " (" + e.getMessage() + ")");
					}
				}
			}
			if (!text.isEmpty() || context == null) return text;
			try {
				String value = FieldEvaluators.evaluate(inner.instr.toString(), context);
				return value == null ? "" : value;
			} catch (Exception e) {
				log.debug("A nested field could not be evaluated: " + inner.instr + " (" + e.getMessage() + ")");
				return "";
			}
		}

		/** The w:t text of the runs, tabs and breaks as whitespace. */
		private static String textOf(List<Object> runs) {
			StringBuilder sb = new StringBuilder();
			for (Object o : runs) {
				Object u = XmlUtils.unwrap(o);
				if (!(u instanceof R)) continue;
				for (Object c : ((R) u).getContent()) {
					Object v = XmlUtils.unwrap(c);
					if (v instanceof Text && c instanceof JAXBElement && "t".equals(((JAXBElement) c).getName().getLocalPart())) sb.append(((Text) v).getValue());
					else if (v instanceof R.Tab) sb.append('\t');
					else if (v instanceof org.docx4j.wml.Br) sb.append('\n');
				}
			}
			return sb.toString();
		}

		private String getInstrText(R run) {
		List<Object> rContent = run.getContent();
		Object item = null;
		Text text = null;
			for (int i=0; i<rContent.size(); i++) {
				item = rContent.get(i);
				if (item instanceof JAXBElement
						&& ((JAXBElement)item).getName().equals(_RInstrText_QNAME)) {
					text = (Text)((JAXBElement)item).getValue();
					break;
				}
			}
			return (text != null ? text.getValue() : null);
		}


		/** Whether the run's {@code w:fldChar} is marked {@code w:dirty} (Word updates such a field on open) */
		/** The begin {@code w:fldChar}'s {@code w:fldLock} in this run.  @since 17.3.9 */
		private boolean isLocked(R r) {
			for (Object o : r.getContent()) {
				Object item = XmlUtils.unwrap(o);
				if (item instanceof FldChar) return ((FldChar) item).isFldLock();
			}
			return false;
		}

		private boolean isDirty(R r) {
			for (Object o : r.getContent()) {
				Object item = XmlUtils.unwrap(o);
				if (item instanceof FldChar) return ((FldChar) item).isDirty();
			}
			return false;
		}

		private Object createFldSimple(String instrText, List<Object> resultList) {
		CTSimpleField fldSimple = Context.getWmlObjectFactory().createCTSimpleField();
			fldSimple.setInstr(instrText);
			if ((resultList != null) && (!resultList.isEmpty())) {
				fldSimple.getContent().addAll(resultList);
			}
			return fldSimple;
		}


		private void copyItems(List<Object> source, int startIdx, int endIdx, List<Object> destination) {
			for (int i=startIdx; i<endIdx; i++) {
				destination.add(source.get(i));
			}
		}


		private STFldCharType getFldCharType(R r) {
		STFldCharType ret = null;
		List<Object> rContent = r.getContent();
		Object item = null;
			if ((rContent != null) && (!rContent.isEmpty())) {
				for (int i=0; i<rContent.size(); i++) {
					item = XmlUtils.unwrap(rContent.get(i));
					if (item instanceof FldChar) {
						ret = ((FldChar)item).getFldCharType();
						break;
					}
				}
			}
			return ret;
		}	
	}
	
}
