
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
package org.docx4j.convert.out.common.writer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.xml.transform.TransformerException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.convert.out.common.XsltCommonFunctions;
import org.docx4j.fonts.RunFontSelector;
import org.docx4j.jaxb.Context;
import org.docx4j.model.fields.FieldValueException;
import org.docx4j.model.fields.FieldContext;
import org.docx4j.model.fields.FieldEvaluators;
import org.docx4j.model.fields.FieldInstruction;
import org.docx4j.model.fields.FldSimpleModel;
import org.docx4j.model.fields.FormattingSwitchHelper;
import org.docx4j.model.fields.docproperty.DocPropertyResolver;
import org.docx4j.model.properties.Property;
import org.docx4j.model.properties.PropertyFactory;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.wml.CTSimpleField;
import org.docx4j.wml.R;
import org.docx4j.wml.RPr;
import org.docx4j.wml.Text;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

public abstract class AbstractFldSimpleWriter extends AbstractSimpleWriter {
	public static final String WRITER_ID = "w:fldSimple";
	private static Logger log = LoggerFactory.getLogger(AbstractFldSimpleWriter.class);

	/**
	 * Property {@code docx4j.convert.out.fields.dateCachedResult}: whether a {@code DATE}
	 * or {@code TIME} field is painted as the result the document stores for it
	 * ({@code true}) or evaluated from the clock at conversion ({@code false}, the
	 * default, as docx4j has always done).
	 *
	 * <p>Word rewrites both whenever it opens a document, update or no update (measured:
	 * the files Word re-saved without a field update carry the day's date in body and
	 * footer alike), so what the file stores is the date Word last touched it and what
	 * Word's PDF paints is the date of the conversion.  A comparison of docx4j's output
	 * against a Word PDF cut on another day therefore differs on every such line for no
	 * reason of layout; with the property on, docx4j paints the file's own date, which is
	 * the reference's date when the reference was cut from that file.  It is also what
	 * makes a conversion reproducible.</p>
	 *
	 * <p>It is deliberately narrow.  Every other field docx4j evaluates - {@code PAGE},
	 * {@code NUMPAGES}, {@code SECTIONPAGES}, {@code PAGEREF} and {@code PRINTDATE} - is
	 * one Word evaluates whatever its update setting: a 14-page document whose header
	 * field stores one number prints "Page 1" to "Page 14" with the update off, a footer
	 * storing {@code 00. XXX. 0000} prints the day's date, and a table of contents whose
	 * 17 entries all store "3" prints 3, 4, 4, 4, 5, 5, ... - so their stored result is
	 * not what any Word output shows, and a switch that painted it would move docx4j away
	 * from every Word rendering.  {@code DOCPROPERTY}, which Word paints stored even when
	 * it updates, has its own property ({@code docPropertyCachedResult}).  A field with
	 * no stored result at all is still evaluated.  PDF and HTML.</p>
	 *
	 * @since 17.2.0
	 */
	public static final String PROPERTY_DATE_CACHED_RESULT = "docx4j.convert.out.fields.dateCachedResult";

	/**
	 * The field types {@link #PROPERTY_DATE_CACHED_RESULT} governs.
	 *
	 * @since 17.2.0
	 */
	protected static final java.util.Set<String> DATE_FIELDS =
			java.util.Collections.unmodifiableSet(new java.util.HashSet<String>(
					java.util.Arrays.asList("DATE", "TIME")));

	/**
	 * Whether this field is to be painted as its stored result rather than evaluated:
	 * {@link #PROPERTY_DATE_CACHED_RESULT} is on, the field is one of {@link #DATE_FIELDS},
	 * and it has a stored result to paint.
	 *
	 * @since 17.2.0
	 */
	protected static boolean paintStoredResult(FieldInstruction instruction, Node cachedResult) {
		if (instruction == null || !DATE_FIELDS.contains(instruction.getName())) return false;
		if (!org.docx4j.Docx4jProperties.getProperty(PROPERTY_DATE_CACHED_RESULT, false)) return false;
		return cachedResultText(cachedResult).trim().length() > 0;
	}

	/** @deprecated since 17.3.5 (CR-067 D2), {@link #paintStoredResult(FieldInstruction, Node)} */
	@Deprecated
	protected static boolean paintStoredResult(FldSimpleModel model) {
		return model != null && paintStoredResult(model.toInstruction(), model.getContent());
	}

	/** The field being written on this thread ({@link #toNode}), for its handlers: its dirty flag and its runs' language */
	private static final ThreadLocal<CTSimpleField> CURRENT_FIELD = new ThreadLocal<CTSimpleField>();

	/** The language of the field being written: its runs' ({@link #runLanguage}), else null */
	private static final ThreadLocal<String> CURRENT_LANGUAGE = new ThreadLocal<String>();

	/**
	 * The context an evaluated field reads: the package, the part being written, the language of the field's own
	 * runs for the day and month names a date picture writes (else the document's), and the conversion's number
	 * symbols setting.
	 *
	 * @since 17.3.5 (CR-067)
	 */
	protected static FieldContext fieldContext(AbstractWmlConversionContext context) {
		String language = CURRENT_LANGUAGE.get();
		FieldContext ctx = FieldContext.of(context.getWmlPackage()).part(context.getCurrentPart())
				.language(language != null ? language : documentLanguage(context));
		if (context.getConversionSettings() != null) ctx.numberSymbols(context.getConversionSettings().getNumberSymbols());
		try {
			if (context.getSections() != null && context.getSections().getCurrentSection() != null) {
				int i = context.getSections().getList().indexOf(context.getSections().getCurrentSection());
				if (i >= 0) ctx.section(i + 1);
			}
		} catch (Exception e) {
			// no sections yet (a part written before the sections are set up): SECTION keeps its cached result
		}
		return ctx.readBookmarks();
	}

	/**
	 * The fields Word paints from their cached result and updates only on F9: painted cached where the document
	 * stores a result, evaluated where it stores none (D3). CR-067 phase 1. A complex field with a separate and nothing
	 * after it stores an empty result and never reaches this writer ({@code FieldsCombiner} leaves it as it is, D35); an
	 * empty {@code w:fldSimple} is one the file wrote so, or a complex field with no separate at all (D32).
	 */
	protected static final java.util.Set<String> CACHED_ELSE_EVALUATED = java.util.Collections.unmodifiableSet(
			new java.util.HashSet<String>(java.util.Arrays.asList("CREATEDATE", "SAVEDATE", "REVNUM", "INFO", "SECTION",
					"QUOTE", "NOTEREF", "USERNAME", "USERINITIALS", "USERADDRESS", "AUTHOR", "COMMENTS", "KEYWORDS",
					"LASTSAVEDBY", "SUBJECT", "TITLE",
					"=", "COMPARE", "IF", // CR-067 phase 2
					"NUMWORDS", "NUMCHARS", "TEMPLATE", "FILENAME", "FILESIZE"))); // CR-067 phase 3

	/** A handler for one of {@link #CACHED_ELSE_EVALUATED}. @since 17.3.5 (CR-067 phase 1) */
	protected static class CachedElseEvaluatedHandler implements FldSimpleStringWriterHandler {
		private final String name;
		protected CachedElseEvaluatedHandler(String name) {
			this.name = name;
		}
		@Override
		public String getName() { return name; }
		@Override
		public String toString(AbstractWmlConversionContext context, FieldInstruction instruction, Node cachedResult) throws TransformerException {
			String cached = cachedResultText(cachedResult);
			boolean stored = cached.trim().length() > 0;
			boolean headerFooter = headerFooterEvaluates(context, instruction);
			if (stored && !isDirty() && !headerFooter) return cached;
			String value;
			try {
				value = headerFooter ? evaluateInHeaderFooter(context, instruction) : evaluate(context, instruction);
			} catch (TransformerException | RuntimeException e) {
				if (!stored) throw e;
				// a dirty field docx4j can't evaluate: its cached result, reported (CR-089 phase 10)
				org.docx4j.convert.out.ConversionReport.report(FIELD_CACHED,
						"the field " + instruction.getText().trim() + ": its cached result, where evaluating it failed: " + e.getMessage());
				log.warn("The field " + instruction.getText().trim() + " couldn't be evaluated; its cached result is written: " + e.getMessage());
				return cached;
			}
			return value == null ? cached : value;
		}
	}

	/**
	 * The report's code for a field whose cached result is written where its evaluation failed (a {@code w:dirty}
	 * field, which Word updates on open): nothing is left out.
	 *
	 * @since 17.3.8 (CR-089 phase 10)
	 */
	public static final String FIELD_CACHED = "render.field.cached";

	/**
	 * The report's code for a field in a header or footer whose document property the package doesn't hold: Word's
	 * text is written ("Error! Unknown document property name."), as Word prints it on every page, where the body
	 * keeps the field's stored result (CR-099 D3). Nothing is left out.
	 *
	 * @since 17.3.9
	 */
	public static final String FIELD_UNKNOWN_PROPERTY = "render.field.unknown_property";

	/**
	 * {@code docx4j.convert.out.fields.headerFooterEvaluated}, default true: a header's or footer's DOCPROPERTY, TITLE,
	 * SECTION, {@code =} and IF fields are evaluated as the FO or HTML is written, as Word evaluates them on every page
	 * with field updates off, where the body keeps their stored results (CR-099 &#xa7;2, D2, D7). false writes them as
	 * stored, as before 17.3.9. It governs headers and footers; {@code docPropertyCachedResult} governs the body.
	 *
	 * @since 17.3.9
	 */
	public static final String PROPERTY_HEADER_FOOTER_EVALUATED = "docx4j.convert.out.fields.headerFooterEvaluated";

	/**
	 * The fields a header or footer evaluates (CR-099 D2 (b)): those Word was measured evaluating there (bridge round
	 * gold-w22: DOCPROPERTY of a core, an extended and a custom property, TITLE, SECTION, formulas and IFs). A field over
	 * PAGE, NUMPAGES or SECTIONPAGES keeps its stored result (D4, D5): {@code FieldsCombiner} locks it.
	 *
	 * @since 17.3.9
	 */
	protected static final java.util.Set<String> HEADER_FOOTER_EVALUATED = java.util.Collections.unmodifiableSet(
			new java.util.HashSet<String>(java.util.Arrays.asList("DOCPROPERTY", "TITLE", "SECTION", "=", "IF")));

	/**
	 * Whether the field being written is one a header or footer evaluates ({@link #HEADER_FOOTER_EVALUATED}), in a
	 * header or footer part, not locked ({@code w:fldLock}, which Word never updates, and which {@code FieldsCombiner}
	 * sets on a field over the page or the page count there), with {@link #PROPERTY_HEADER_FOOTER_EVALUATED} on.
	 *
	 * @since 17.3.9 (CR-099 phase 3)
	 */
	protected static boolean headerFooterEvaluates(AbstractWmlConversionContext context, FieldInstruction instruction) {
		if (instruction == null || !HEADER_FOOTER_EVALUATED.contains(instruction.getName())) return false;
		org.docx4j.openpackaging.parts.Part part = context == null ? null : context.getCurrentPart();
		if (!(part instanceof org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart
				|| part instanceof org.docx4j.openpackaging.parts.WordprocessingML.FooterPart)) {
			return false;
		}
		CTSimpleField field = CURRENT_FIELD.get();
		if (field != null && field.isFldLock()) return false;
		return org.docx4j.Docx4jProperties.getProperty(PROPERTY_HEADER_FOOTER_EVALUATED, true);
	}

	/** The document statistics Word computes from its own layout or text when it evaluates a DOCPROPERTY of them, not
	 *  from {@code docProps/app.xml}: 13459's footer prints "of 30" from {@code DOCPROPERTY Pages}, where app.xml says 1
	 *  (gate x677).  @since 17.3.9 */
	private static final java.util.Set<String> LIVE_STATISTICS = java.util.Collections.unmodifiableSet(
			new java.util.HashSet<String>(java.util.Arrays.asList("PAGES", "WORDS", "CHARACTERS", "CHARACTERSWITHSPACES",
					"LINES", "PARAGRAPHS", "TOTALEDITINGTIME")));

	/** A date and time as a property part stores it (ISO 8601: {@code vt:filetime}, {@code dcterms:modified}). */
	private static final java.util.regex.Pattern ISO_DATE_TIME = java.util.regex.Pattern.compile(
			"\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}(:\\d{2}(\\.\\d+)?)?(Z|[+-]\\d{2}:?\\d{2})?");

	/**
	 * Whether a DOCPROPERTY in a header or footer keeps its stored result, though Word evaluates it there: a statistic
	 * Word computes itself ({@code Pages}, {@code Words} and the like), or a date property, which docx4j can't write as
	 * Word writes it. Word writes a date in the machine's locale and time zone, with or without a {@code \@} picture,
	 * where the evaluator gives the value as stored, in ISO 8601, or applies a picture to it wrongly (gates x677, x678:
	 * ndb 1ba087fe62's {@code LastSavedTime} "8/12/2026 1:43 PM" in Word, "2026-12-08T02:43:00Z" evaluated;
	 * 5fbd8a7228's {@code StartDate \@ "dd/MM/yyyy"} "10/03/2016" in Word, "01/10/2022" evaluated). So a property whose
	 * value is stored as a date (ISO 8601) keeps the field's stored result, which Word wrote on its last update.
	 * {@code FieldsCombiner} applies the same test to a nested DOCPROPERTY.
	 *
	 * @param context the package's field context, whose properties are read; null tests the statistics alone
	 * @since 17.3.9 (CR-099 phase 3)
	 */
	public static boolean storedInHeaderFooter(FieldInstruction instruction, org.docx4j.model.fields.FieldContext context) {
		if (instruction == null || !"DOCPROPERTY".equals(instruction.getName())) return false;
		String key = instruction.getArgument();
		if (key == null) return false;
		if (LIVE_STATISTICS.contains(key.trim().toUpperCase(java.util.Locale.ROOT))) return true;
		if (context == null) return false;
		try {
			String raw = context.properties().getValue(key);
			return raw != null && ISO_DATE_TIME.matcher(raw.trim()).matches();
		} catch (Exception e) {
			return false; // absent: evaluated, and so Word's text for it
		}
	}

	/**
	 * A header's or footer's field as Word shows it on every page: its value; for a property the package holds no
	 * value for, Word's text (an unknown DOCPROPERTY's error text, reported as {@link #FIELD_UNKNOWN_PROPERTY}, or an
	 * empty TITLE); or null where docx4j can't evaluate it, and the stored result is written.
	 *
	 * @since 17.3.9 (CR-099 phase 3)
	 */
	protected static String evaluateInHeaderFooter(AbstractWmlConversionContext context, FieldInstruction instruction)
			throws TransformerException {
		try {
			return FieldEvaluators.evaluateOrAbsent(instruction, fieldContext(context));
		} catch (org.docx4j.model.fields.PropertyAbsentException absent) {
			String shown = absent.getResult();
			if (shown != null && shown.length() > 0) {
				org.docx4j.convert.out.ConversionReport.report(FIELD_UNKNOWN_PROPERTY,
						"the field " + instruction.getText().trim() + " in a header or footer: " + absent.getMessage()
						+ "; Word's text is written: " + shown);
				log.warn("The field " + instruction.getText().trim() + " in a header or footer names a property the package"
						+ " doesn't hold; Word's text is written: " + shown);
			}
			return shown;
		} catch (Docx4JException e) {
			throw new TransformerException(e);
		}
	}

	/**
	 * Whether the field being written is marked {@code w:dirty}: Word updates such a field when it opens the document
	 * (a complex field's begin {@code w:fldChar}, carried by {@code FieldsCombiner}), so the writers evaluate it, where
	 * before 17.3.8 they painted its cached result (CR-089 phase 10).
	 *
	 * @since 17.3.8
	 */
	protected static boolean isDirty() {
		CTSimpleField field = CURRENT_FIELD.get();
		return field != null && field.isDirty();
	}

	/**
	 * The language in effect on the field's first run (its direct {@code w:lang}, its character style's, the
	 * paragraph's style's, the document's defaults'), in which Word writes a date picture's day and month names and
	 * AM/PM designator (CR-089 round cr089-at3); null where none states one.  A field with no run, the paragraph's.
	 *
	 * @since 17.3.8 (CR-089 phase 10)
	 */
	protected static String runLanguage(AbstractWmlConversionContext context, CTSimpleField field) {
		R r = null;
		if (field != null) {
			for (Object o : field.getContent()) {
				if (o instanceof R) {
					r = (R) o;
					break;
				}
			}
		}
		return FieldContext.runLanguage(context.getWmlPackage(), r, context.getCurrentPPr());
	}

	/**
	 * The field's result through {@link FieldEvaluators}, or null where it keeps its cached result.
	 *
	 * @since 17.3.5 (CR-067)
	 */
	protected static String evaluate(AbstractWmlConversionContext context, FieldInstruction instruction) throws TransformerException {
		try {
			return FieldEvaluators.evaluate(instruction, fieldContext(context));
		} catch (Docx4JException e) {
			throw new TransformerException(e);
		}
	}

	public interface FldSimpleWriterHandler {
		public String getName();
	}
	
	public interface FldSimpleNodeWriterHandler extends FldSimpleWriterHandler {

		public static final int PROCESS_NONE = 0;
		public static final int PROCESS_APPLY_STYLE = 1;
		public static final int PROCESS_WRAP_APPLY_STYLE = 2;

		public int getProcessType();

		/**
		 * @deprecated since 17.3.5 (CR-067 D2): implement
		 *             {@link #toNode(AbstractWmlConversionContext, FieldInstruction, Node, Document)}. One of the two
		 *             must be overridden; each delegates to the other.
		 */
		@Deprecated
		default Node toNode(AbstractWmlConversionContext context, FldSimpleModel model, Document doc)
				throws TransformerException {
			return toNode(context, model.toInstruction(), model.getContent(), doc);
		}

		/**
		 * The node for the field.
		 *
		 * @param instruction the field's instruction, parsed
		 * @param cachedResult the result the document stores for the field (its content), or null
		 * @since 17.3.5 (CR-067)
		 */
		default Node toNode(AbstractWmlConversionContext context, FieldInstruction instruction, Node cachedResult, Document doc)
				throws TransformerException {
			return toNode(context, FldSimpleModel.of(instruction, null, cachedResult), doc);
		}

		/**
		 * Text representative of what the node will render as (eg "๑" for an
		 * fo:page-number in a section using thaiNumbers), so the right font can be
		 * selected for it; null (the default) is treated as the digit "1".
		 *
		 * @since 17.0.3
		 */
		default String getSampleText(AbstractWmlConversionContext context, FieldInstruction instruction, Node cachedResult) {
			return getSampleText(context, FldSimpleModel.of(instruction, null, cachedResult));
		}

		/** @deprecated since 17.3.5 (CR-067 D2): override {@link #getSampleText(AbstractWmlConversionContext, FieldInstruction, Node)} */
		@Deprecated
		default String getSampleText(AbstractWmlConversionContext context, FldSimpleModel model) {
			return null;
		}
	}
	
	public interface FldSimpleStringWriterHandler extends FldSimpleWriterHandler {
		/**
		 * @deprecated since 17.3.5 (CR-067 D2): implement
		 *             {@link #toString(AbstractWmlConversionContext, FieldInstruction, Node)}. One of the two must be
		 *             overridden; each delegates to the other.
		 */
		@Deprecated
		default String toString(AbstractWmlConversionContext context, FldSimpleModel model) throws TransformerException {
			return toString(context, model.toInstruction(), model.getContent());
		}

		/**
		 * The field's text.
		 *
		 * @param instruction the field's instruction, parsed
		 * @param cachedResult the result the document stores for the field (its content), or null
		 * @since 17.3.5 (CR-067)
		 */
		default String toString(AbstractWmlConversionContext context, FieldInstruction instruction, Node cachedResult) throws TransformerException {
			return toString(context, FldSimpleModel.of(instruction, null, cachedResult));
		}
	}

	
	protected static class DateHandler implements FldSimpleStringWriterHandler {
		@Override
		public String getName() { return "DATE"; }

		@Override
		public String toString(AbstractWmlConversionContext context, FieldInstruction instruction, Node cachedResult) throws TransformerException {
			return evaluate(context, instruction); // the context's clock, at the document's language
		}
	}
	
	protected static class TimeHandler implements FldSimpleStringWriterHandler {
		@Override
		public String getName() { return "TIME"; }

		@Override
		public String toString(AbstractWmlConversionContext context, FieldInstruction instruction, Node cachedResult) throws TransformerException {
			return evaluate(context, instruction); // the context's clock, at the document's language
		}
	}
	
	/** SET paints nothing: Word stores its value under a bookmark and shows no result (measured 2026-10-28, CR-067 section 13.2). @since 17.3.5 */
	protected static class SetHandler implements FldSimpleStringWriterHandler {
		@Override
		public String getName() { return "SET"; }

		@Override
		public String toString(AbstractWmlConversionContext context, FieldInstruction instruction, Node cachedResult) throws TransformerException {
			return "";
		}
	}

	//PRINTDATE is treated as the current date, the conversion process is seen as 'printing'
	protected static class PrintdateHandler implements FldSimpleStringWriterHandler {
		@Override
		public String getName() { return "PRINTDATE"; }

		@Override
		public String toString(AbstractWmlConversionContext context, FieldInstruction instruction, Node cachedResult) throws TransformerException {
			return evaluate(context, instruction); // the context's clock, at the document's language
		}
	}

	/**
	 * The document's own language ({@code w:docDefaults/w:rPrDefault/w:rPr/w:lang}), in
	 * which Word writes the month and day names a date field prints; null where the
	 * document does not state one, which leaves the platform default as before.
	 *
	 * <p>Measured against Word 365 on two Turkish documents: Word's {@code DATE} reads
	 * "6 Eyl&uuml;l 2026" (270.1..325.1) where docx4j's read "7 September 2026"
	 * (256.5..338.8).</p>
	 *
	 * @since 17.1.0
	 */
	protected static String documentLanguage(AbstractWmlConversionContext context) {
		try {
			org.docx4j.wml.CTLanguage lang = context.getWmlPackage().getMainDocumentPart()
					.getStyleDefinitionsPart(false).getJaxbElement()
					.getDocDefaults().getRPrDefault().getRPr().getLang();
			String val = lang == null ? null : lang.getVal();
			return (val == null || val.trim().length() == 0) ? null : val.trim();
		} catch (Exception e) {
			return null;
		}
	}

	protected static class DocPropertyHandler implements FldSimpleStringWriterHandler {
		@Override
		public String getName() { return "DOCPROPERTY"; }

		@Override
		public String toString(AbstractWmlConversionContext context, FieldInstruction instruction, Node cachedResult) throws TransformerException {
			/* Word does not re-evaluate a DOCPROPERTY when it opens or prints a document:
			 * it paints the result the field cached, and only F9 (or an explicit update)
			 * changes it.  Where the two have diverged, the cached result is therefore
			 * what a reader of Word's own PDF sees.  Measured on a document whose
			 * docProps/custom.xml says invoice_nr=1018 and mwst-nr=CHE-258.324.254 while
			 * document.xml caches 10518 and CHE-XXX.xxx.xxx.xxx: Word prints the cached
			 * text on all three of the lines involved, and printing the evaluated one was
			 * that document's whole parity loss.
			 * Set docx4j.convert.out.fields.docPropertyCachedResult to false to evaluate
			 * the property instead.  @since 17.1.0
			 * In a header or footer Word evaluates it on every page instead, and prints its error text for a property
			 * the package lacks (CR-099 D2, D3; gold-w22).  @since 17.3.9 */
			if (headerFooterEvaluates(context, instruction)) {
				if (storedInHeaderFooter(instruction, fieldContext(context))) return cachedResultText(cachedResult);
				String value = evaluateInHeaderFooter(context, instruction);
				return value != null ? value : cachedResultText(cachedResult);
			}
			if (org.docx4j.Docx4jProperties.getProperty(
					"docx4j.convert.out.fields.docPropertyCachedResult", true)) {
				String cached = cachedResultText(cachedResult);
				if (cached.trim().length() > 0) return cached;
			}
			String value = evaluate(context, instruction); // the property, with the field's switches (CR-067)
			if (value == null) {
				// The document property doesn't exist (or has no value).  Word displays
				// the field's cached result in that case, so we do the same, rather than
				// failing the export.  @since 17.0.5
				String cached = cachedResultText(cachedResult);
				log.warn("No value found for DOCPROPERTY " + instruction.getArgument() + "; using the cached field result '" + cached + "'");
				return cached;
			}
			return value;
		}
	}

	/**
	 * The text of the field's cached result (the content of the w:fldSimple, which for a
	 * complex field is its result runs; see FieldsCombiner), or "" if there is none.
	 * It is what Word shows for a field it can't evaluate.
	 *
	 * @since 17.0.5
	 */
	protected static String cachedResultText(Node content) {
		String text = (content == null ? null : content.getTextContent());
		return (text == null ? "" : text);
	}

	/** @deprecated since 17.3.5 (CR-067 D2), {@link #cachedResultText(Node)} */
	@Deprecated
	protected static String cachedResultText(FldSimpleModel model) {
		return cachedResultText(model == null ? null : model.getContent());
	}
	
	//NB, see also FldSimpleWriter, where PAGE handler is defined.
	
	
	//These are the specific handlers, that are implemented
	protected Map<String, FldSimpleWriterHandler> handlers = 
			new HashMap<String, FldSimpleWriterHandler>();
	
	//This handler get's called, if a specific handler isn't available
	//it should just return the result in the document as it's own result.
	protected FldSimpleNodeWriterHandler defaultHandler = null;
	
	protected String elementNs = null;
	protected String elementName = null;
	
	protected AbstractFldSimpleWriter(String elementNs, String elementName) {
		super(WRITER_ID);
		registerHandlers();
		defaultHandler = createDefaultHandler();
		this.elementNs = elementNs;
		this.elementName = elementName;
	}

	protected void registerHandlers() {
		for (String name : CACHED_ELSE_EVALUATED) registerHandler(new CachedElseEvaluatedHandler(name));
		registerHandler(new DateHandler());
		registerHandler(new TimeHandler());
		registerHandler(new PrintdateHandler());
		registerHandler(new DocPropertyHandler());
		registerHandler(new SetHandler());
	}
	
	protected void registerHandler(FldSimpleWriterHandler handler) {
		handlers.put(handler.getName(), handler);
	}
	
	protected FldSimpleNodeWriterHandler createDefaultHandler() {
		return new FldSimpleNodeWriterHandler() {
			@Override
			public String getName() {
				return "*";
			}
			
			@Override
			public Node toNode(AbstractWmlConversionContext context, FieldInstruction instruction, Node cachedResult, Document doc) throws TransformerException {
				return cachedResult;
			}

			@Override
			public int getProcessType() {
				return PROCESS_NONE;
			}
		};
	}

	@Override
	public Node toNode(AbstractWmlConversionContext context, Object unmarshalledNode, Node content, TransformState state, Document doc) throws TransformerException {
	CTSimpleField field = (CTSimpleField)unmarshalledNode;
		CTSimpleField previousField = CURRENT_FIELD.get();
		String previousLanguage = CURRENT_LANGUAGE.get();
		CURRENT_FIELD.set(field);
		CURRENT_LANGUAGE.set(runLanguage(context, field));
		try {
			return writeField(context, field, content, doc);
		} finally {
			CURRENT_FIELD.set(previousField);
			CURRENT_LANGUAGE.set(previousLanguage);
		}
	}

	private Node writeField(AbstractWmlConversionContext context, CTSimpleField field, Node content, Document doc) throws TransformerException {
		FieldInstruction instruction = FieldInstruction.parse(field.getInstr());
		
		log.debug("looking for handler for " + instruction.getName());
		
		FldSimpleWriterHandler handler = handlers.get(instruction.getName());
		FldSimpleNodeWriterHandler nodeHandler = null;
		Node ret = null;
		String value = null;
		if (handler != null && paintStoredResult(instruction, content)) {
			// docx4j.convert.out.fields.dateCachedResult: the stored result, as the
			// default handler paints it for a field type we have no handler for
			log.debug(".. painting the stored result (" + PROPERTY_DATE_CACHED_RESULT + ")");
			handler = null;
		}
		if (handler == null) {
			handler = defaultHandler;
			log.debug(".. using  defaultHandler" );
		} else {
			log.debug(".. got it .. " + handler.getClass().getName());			
		}
		
		/*
		 * There are three cases for the formatting of the result:
		 * 
		 * \* CHARFORMAT applies the formatting of the first character of 
		 *    the instrText (not the existing result!) to the entire result
		 * 
		 * \* MERGEFORMAT reuses the formatting of the existing result
		 * 
		 * If neither is present, the existing formatting of the 
		 * instrText is used (the formatting of the existing formatting is
		 * ignored), ie CHARFORMAT is assumed.
		 * 
		 * The above concepts only apply to complex fields!!
		 * We could honour them in our simple fields though, if
		 * we carried the appropriate formatting over
		 * in FieldsCombiner (maybe it does that already?)
		 * 
		 * As these general formatting switches don't apply
		 * to a field which is simple, we'd have to distinguish 
		 * converted ones from ones which were already simple.
		 * 
		 */		
		if (handler instanceof FldSimpleNodeWriterHandler) {
			
			nodeHandler = (FldSimpleNodeWriterHandler)handler;
			ret = nodeHandler.toNode(context, instruction, content, doc);
			switch (nodeHandler.getProcessType()) {
				case FldSimpleNodeWriterHandler.PROCESS_NONE:
					break;
				case FldSimpleNodeWriterHandler.PROCESS_APPLY_STYLE:
					applyStyle(context, field, ret, nodeHandler.getSampleText(context, instruction, content));
					break;
				case FldSimpleNodeWriterHandler.PROCESS_WRAP_APPLY_STYLE:
					ret = wrap(context, ret, doc);
					applyStyle(context, field, ret, nodeHandler.getSampleText(context, instruction, content));
					break;
			}
		}
		else { // FldSimpleStringWriterHandler

			value = ((FldSimpleStringWriterHandler)handler).toString(context, instruction, content);
			if (content != null && value != null && value.equals(cachedResultText(content)) && liveAndDeletedResult(field)) {
				// the stored result, part of it deleted (a compare's footer: the new value inserted, the old
				// deleted): its runs as they are, each with its own mark, not one text in the first run's
				// formatting, which would draw the deleted part as live.  @since 17.3.9
				return content;
			}
			ret = wrap(context, value, doc);
			// applyStyle treats all 3 cases like CHARFORMAT,
			// so implementing MERGEFORMAT is a TODO
			applyStyle(context, field, ret, value);
		}
		return ret;
	}

	/** Whether the field's stored result holds deleted text ({@code w:delText}) beside text which is not */
	private static boolean liveAndDeletedResult(CTSimpleField field) {
		boolean live = false, deleted = false;
		for (Object o : field.getContent()) {
			Object u = org.docx4j.XmlUtils.unwrap(o);
			if (!(u instanceof R)) continue;
			for (Object c : ((R) u).getContent()) {
				Object v = org.docx4j.XmlUtils.unwrap(c);
				if (v instanceof org.docx4j.wml.DelText) deleted = true;
				else if (v instanceof Text && ((Text) v).getValue() != null && !((Text) v).getValue().isEmpty()) live = true;
			}
		}
		return live && deleted;
	}

	protected Node wrap(AbstractWmlConversionContext context, String result, Document doc) {
		
		RPr rPr = null;
		Node node = null;
		if (result != null) {
			node = createNode(doc);
			if (result.length() > 0) {
				node.setTextContent(result);
			}
		}
		return node;
	}

	protected Node wrap(AbstractWmlConversionContext context, Node node, Document doc) {
		
		Node wrapper = null;
		if (node != null) {
			wrapper = createNode(doc);
			wrapper.appendChild(node);
		}
		return wrapper;
	}

	/**
	 * Apply the formatting specified in the rPr node (if any).
	 *
	 * @param context
	 * @param fldSimpleModel
	 * @param node
	 */
	protected void applyStyle(AbstractWmlConversionContext context, CTSimpleField field, Node node) {
		applyStyle(context, field, node, null);
	}

	/** @deprecated since 17.3.5 (CR-067 D2), {@link #applyStyle(AbstractWmlConversionContext, CTSimpleField, Node)} */
	@Deprecated
	protected void applyStyle(AbstractWmlConversionContext context, FldSimpleModel fldSimpleModel, Node node) {
		applyStyle(context, fldSimpleModel.getFldSimple(), node, null);
	}

	/** @deprecated since 17.3.5 (CR-067 D2), {@link #applyStyle(AbstractWmlConversionContext, CTSimpleField, Node, String)} */
	@Deprecated
	protected void applyStyle(AbstractWmlConversionContext context, FldSimpleModel fldSimpleModel, Node node, String resultText) {
		applyStyle(context, fldSimpleModel.getFldSimple(), node, resultText);
	}

	/**
	 * Apply the formatting specified in the rPr node (if any), including the font.
	 *
	 * @param context
	 * @param fldSimpleModel
	 * @param node
	 * @param resultText the text of the field result, where it is known; it is used
	 *        to select the font (which of w:ascii, w:hAnsi, w:eastAsia, w:cs applies
	 *        depends on the characters).  May be null.
	 * @since 17.0.3
	 */
	protected void applyStyle(AbstractWmlConversionContext context, CTSimpleField ctSimpleField, Node node, String resultText) {
		RPr rPr = null;
		if (node != null) {
			R r = ctSimpleField == null ? null : getR(ctSimpleField.getContent());
			rPr = (r == null ? null : r.getRPr());
			if (rPr != null) {
				List<Property> properties = PropertyFactory.createProperties(context.getWmlPackage(), rPr);
				if ((properties != null) && (!properties.isEmpty())) {
					applyProperties(properties, node);
				}
			}
			// NB rPr may be null here; RunFontSelector will still resolve a font
			// from docDefaults/the default paragraph style
			applyFont(context, rPr, resultText, node);
		}
	}

	/**
	 * Set the font on a node we generated for a field result.
	 *
	 * PropertyFactory.createProperties doesn't handle w:rFonts, since for an ordinary
	 * run, the font is chosen per w:t (by RunFontSelector, which needs the actual
	 * characters in order to choose between w:ascii, w:hAnsi, w:eastAsia and w:cs).
	 * The nodes we generate for a field have no w:t, so unless we do this, they'd be
	 * rendered in the renderer's default font, and a PAGE field in a footer would be
	 * in a different font to the surrounding text.
	 *
	 * @since 17.0.3
	 */
	protected void applyFont(AbstractWmlConversionContext context, RPr rPr, String resultText, Node node) {

		if (!(node instanceof Element)) return;

		RunFontSelector runFontSelector = context.getRunFontSelector();
		if (runFontSelector == null) return;

		// Use the actual field result where we know it, so that the font selection
		// algorithm sees the characters which will be rendered. Otherwise assume a
		// digit, since these fields (PAGE, NUMPAGES, SECTIONPAGES) are numeric.
		Text sample = Context.getWmlObjectFactory().createText();
		sample.setValue(((resultText == null) || (resultText.length() == 0)) ? "1" : resultText);

		Object fontResult = null;
		try {
			/* The containing paragraph isn't reachable from the field itself (it is
			 * unmarshalled on its own, so the result run's parent is the CTSimpleField),
			 * so the pPr is passed to us; see AbstractWmlConversionContext#getCurrentPPr.
			 * Where it is null, RunFontSelector falls back to the default paragraph style. */
			fontResult = runFontSelector.fontSelector(context.getCurrentPPr(), rPr, sample);
		} catch (Exception e) {
			// Not fatal; the field is simply rendered in the default font, as it was before
			log.warn("Couldn't determine font for field result: " + e.getMessage(), e);
			return;
		}
		if (!(fontResult instanceof DocumentFragment)) return;

		Node styled = ((DocumentFragment)fontResult).getFirstChild();
		if (styled instanceof Element) {
			/* The font may not actually have these characters - an embedded font is
			 * commonly a subset, and a page number is produced at render time, so the
			 * author's subset need not contain the digits.  Leave it unset in that case,
			 * so the result is rendered in an inherited font rather than as .notdef. */
			if (!XsltCommonFunctions.fontCanRender(
					context.getWmlPackage().getFontMapper(), (Element)styled, sample.getValue())) return;
			applyFont((Element)styled, (Element)node);
		}
	}

	/**
	 * Copy the font which RunFontSelector set on 'source' (an element it created,
	 * belonging to some other document) to 'target'.  How that is represented
	 * differs between output formats, so this is a no-op here.
	 *
	 * @since 17.0.3
	 */
	protected void applyFont(Element source, Element target) {
		// see subclasses
	}

	private Node createNode(Document doc) {
		return ((elementNs != null) && (elementNs.length() > 0) ?
				doc.createElementNS(elementNs, elementName) :
				doc.createElement(elementName));
	}

	private R getR(List<Object> content) {
		for (int i=0; i<content.size(); i++) {
			if (content.get(i) instanceof R) {
				return (R)content.get(i);
			}
		}
		return null;
	}

	protected abstract void applyProperties(List<Property> properties, Node node);

}
