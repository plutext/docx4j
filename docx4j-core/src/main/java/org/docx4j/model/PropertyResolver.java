package org.docx4j.model;


import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.model.color.ResolvedColor;
import org.docx4j.model.color.ThemeColors;
import org.docx4j.model.color.WordColors;
import org.docx4j.model.styles.StyleTree;
import org.docx4j.model.styles.BasedOnChains;
import org.docx4j.model.styles.StyleUtil;
import org.docx4j.model.table.CellContext;
import org.docx4j.model.table.TableContext;
import org.docx4j.openpackaging.exceptions.CyclicStylesException;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart;
import org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart;
import org.docx4j.wml.CTBorder;
import org.docx4j.wml.CTShd;
import org.docx4j.wml.CTTblPrBase;
import org.docx4j.wml.Color;
import org.docx4j.wml.CTTblStylePr;
import org.docx4j.wml.DocDefaults;
import org.docx4j.wml.HpsMeasure;
import org.docx4j.wml.JcEnumeration;
import org.docx4j.wml.P;
import org.docx4j.wml.PPr;
import org.docx4j.wml.ParaRPr;
import org.docx4j.wml.RPr;
import org.docx4j.wml.RStyle;
import org.docx4j.wml.Style;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.TblPr;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.docx4j.wml.U;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Works out the properties which actually apply to a paragraph, a run, a paragraph mark
 * or a table, following the order ECMA-376 17.7.2 gives and Word applies:
 *
 * <pre>
 *   effectivePPr(direct)       = docDefaults.pPr + chainPPr(styleOf(direct)) + direct
 *   effectiveRPr(direct, pPr)  = docDefaults.rPr + chainRPr(styleOf(pPr)) + chainRPr(direct.rStyle) + direct
 *   paragraphMarkRPr(pPr)      = docDefaults.rPr + chainRPr(styleOf(pPr)) + pPr.rPr
 *   tableStyle(tblPr)          = built-in Normal Table (where its chain reaches a style named "Normal Table",
 *                                or there is none) + the chain above that + tblPr
 *
 *   in a table cell, given its CellContext (since 17.3.1):
 *   effectivePPr(direct, ctx)  = docDefaults.pPr + table(ctx).pPr + chainPPr(styleOf(direct)) [+ jc exception] + direct
 *   effectiveRPr(direct, pPr, ctx)
 *                              = docDefaults.rPr + level(table(ctx).rPr, chainRPr(styleOf(pPr))) [+ size exception]
 *                                + chainRPr(direct.rStyle) + direct
 *   table(ctx)                 = the table style's own pPr/rPr, then its conditional formats which
 *                                apply, in ECMA-376-1 17.7.6 order
 * </pre>
 *
 * where {@code styleOf(pPr)} is the paragraph's {@code w:pStyle} if it names a style that
 * exists, else the {@code w:default="1"} paragraph style (Word writes no {@code w:pStyle}
 * for it and treats a missing style as it), and {@code chainPPr}/{@code chainRPr} are a
 * style's {@code w:basedOn} chain merged root-first without the document defaults
 * ({@link #getChainPPr(String)}, {@link #getChainRPr(String)}).  The merging itself is
 * {@link org.docx4j.model.styles.StyleUtil#apply}, driven by
 * {@link org.docx4j.model.styles.PropertyCatalogue}.  Numbering level indents are folded
 * in per layer through the numbering part.
 *
 * <p><b>Tables</b> (since 17.3.1).  A table style reaches a paragraph only where the caller
 * hands the resolver the paragraph's {@link CellContext}: the overloads which take none know
 * nothing of tables.</p>
 * <ul>
 * <li>The context comes from a {@link org.docx4j.model.table.TableContextTracker} during a
 *     walk (the FO visitor's, and {@code FontsAnalysis}'s), or from {@link #cellContextOf(P)}
 *     for one paragraph, which costs a walk of its table per call.  It is null outside a
 *     table, and in a text box, note or comment reached from a cell: Word gives those none of
 *     the table's formatting.</li>
 * <li>Which table style applies is decided by its <em>name</em>, as Word decides it
 *     ({@link #getEffectiveTableStyle(TblPr)}, {@link #getTableStyleChain(String)}).</li>
 * <li>The size and justification exception of [MS-DOCX]'s
 *     {@code overrideTableStyleFontSizeAndJustification} applies below compatibility mode 15
 *     only, where that setting is not on ({@link #appliesTableStyleSizeJcException()}); the
 *     size half wherever the table style formats text at all
 *     ({@link CellContext#styleFormatsText()}), giving the table level's size, docDefaults'
 *     where the style states none (CR-030 §5.3 follow-up).</li>
 * <li>The table writers take their rows' and cells' conditions from the same
 *     {@link org.docx4j.model.table.TableContext}, so a cell's borders and shading and its
 *     text come from one reading of the table.</li>
 * <li>The outputs which name styles (HTML, and PDF through the XSLT pathway) resolve through
 *     synthetic styles instead: {@code ParagraphStylesInTableFix} gives each table paragraph
 *     one, named and built here ({@link #styleIdFor}, {@link #syntheticStyle}).  Code which
 *     compares style ids (numbering, STYLEREF) asks {@link #sourceStyleOf} for the
 *     document's own.</li>
 * </ul>
 *
 * <p><b>Colours</b> (since 17.3.3).  A resolved colour's {@code w:themeColor} (or a shading's
 * {@code w:themeFill}) is what Word draws, the value beside it a cache which can be stale:
 * {@link #resolveColor(Color)} and its overloads give the colour drawn, in the document's
 * {@link #getThemeColors()} (CR-034).  A colour inherits as one: a layer stating a value or a
 * theme reference replaces the value, the reference, the tint and the shade below it
 * ({@link org.docx4j.model.styles.StyleUtil#apply(Color, Color)}).</p>
 *
 * <p><b>Live objects.</b>  What the style overloads and {@link #getEffectivePPr(PPr)}
 * return is cached and shared: clone it before changing it.  The cached objects share no
 * leaf with the styles part, and resolution writes nothing into the part.</p>
 *
 * <p><b>Threads.</b>  One resolver is cached on the MainDocumentPart for the life of the
 * package ({@code MainDocumentPart.getPropertyResolver()}) and may be used from several
 * threads at once; a style <em>added</em> to the styles part afterwards is found, a style
 * <em>modified</em> or <em>removed</em> needs {@link #refresh()}.  To add a style while
 * another thread resolves, add it holding the styles list's monitor,
 * {@code synchronized (stylesPart.getJaxbElement().getStyle()) { ... }}: the resolver holds it
 * whenever it reads the list again ({@link #activateStyle(org.docx4j.wml.Style)} too).  Until
 * 17.3.8 there was no lock to share, and a style added while another thread read the list
 * could stay unseen until the next was added.</p>
 *
 * <p>The design and its measurements are in
 * {@code docs/developer/change-requests/CR-015-property-resolution.md}, and for tables in
 * {@code CR-030-table-conditions-in-the-resolver.md}.</p>
 *
 * @author jharrop
 */
public class PropertyResolver {
	
	private static Logger log = LoggerFactory.getLogger(PropertyResolver.class);
	
	private PPr documentDefaultPPr;
	private RPr documentDefaultRPr;
	
	public RPr getDocumentDefaultRPr() {
		return documentDefaultRPr;
	}
	public PPr getDocumentDefaultPPr() {
		return documentDefaultPPr;
	}

	private StyleDefinitionsPart styleDefinitionsPart;
	
	/**
	 * All styles in the Style Definitions Part.
	 */
	private org.docx4j.wml.Styles styles;

	/**
	 * Map of all styles in the Style Definitions Part,
	 * keyed by styleId.
	 * Access it via getLiveStyle, which falls back to rescanning the styles part,
	 * so a style added to the part after this map was built is still found.
	 */
	private final java.util.Map<String, org.docx4j.wml.Style>  liveStyles = new java.util.concurrent.ConcurrentHashMap<String, org.docx4j.wml.Style>();

	/** How many styles the part held when liveStyles was last scanned; a miss rescans only when that has changed. */
	private volatile int scannedStyleCount = -1;

	/**
	 * The style each style is in effect based on, as Word has it once loaded: worked out once a style and kept,
	 * until the styles are scanned again.
	 */
	private final BasedOnChains basedOnChains = new BasedOnChains(new BasedOnChains.Source() {

		@Override
		public Style style(String styleId) {
			return styleId == null ? null : liveStyles.get(styleId);
		}

		@Override
		public String defaultStyleId(String type) {
			if ("paragraph".equals(type)) return defaultParagraphStyleId;
			if ("character".equals(type)) return defaultCharacterStyleId;
			if ("table".equals(type)) return defaultTableStyleId;
			if ("numbering".equals(type)) {
				java.util.List<Style> list = styles.getStyle();
				synchronized (list) { // the lock a caller adding a style holds (Threads, above)
					for (Style s : list) {
						if ("numbering".equals(s.getType()) && s.isDefault() && s.getStyleId() != null) return s.getStyleId();
					}
				}
			}
			return null;
		}

		@Override
		public int position(String styleId) {
			java.util.Map<String, Integer> positions = stylePositions;
			if (positions == null) {
				positions = new java.util.HashMap<String, Integer>();
				int i = 0;
				java.util.List<Style> list = styles.getStyle();
				synchronized (list) { // the lock a caller adding a style holds (Threads, above)
					for (Style s : list) {
						if (s.getStyleId() != null) positions.putIfAbsent(s.getStyleId(), i);
						i++;
					}
				}
				stylePositions = positions;
			}
			Integer at = positions.get(styleId);
			return at == null ? Integer.MAX_VALUE : at;
		}
	});

	/** Each style's place in the styles part, made when a cycle is to be broken; null until then, and after a scan */
	private volatile java.util.Map<String, Integer> stylePositions;

	/** The effective bases, of the styles as the part now has them (styles added since the last scan are read first) */
	private BasedOnChains basedOnChains() {
		java.util.List<Style> list = styles.getStyle();
		if (list.size() != scannedStyleCount) {
			synchronized (list) { // the lock a caller adding a style holds (Threads, above)
				if (list.size() != scannedStyleCount) scanStyles();
			}
		}
		return basedOnChains;
	}

	/**
	 * The id of the style this one is in effect based on, as Word has it once it has loaded the styles: the style
	 * its w:basedOn names, or, where that would put it more than 23 levels from its chain's root, the default
	 * style of its type ({@link BasedOnChains}, which has the rule and what is not followed of Word).  Null for a
	 * style based on nothing, or on a style which doesn't exist, and for an id which names no style.
	 *
	 * <p>The answer for anything which walks up from a style: {@link #ancestry} is this, repeated.</p>
	 *
	 * @since 17.3.8
	 */
	public String getEffectiveBasedOn(String styleId) {
		return basedOnChains().effectiveBase(styleId);
	}

	/**
	 * The style's level in its w:basedOn chain as Word counts it, the chain's root being 1 and 23 the deepest;
	 * 0 for an id which names no style.
	 *
	 * @since 17.3.8
	 */
	public int getBasedOnLevel(String styleId) {
		return basedOnChains().level(styleId);
	}
	
	private NumberingDefinitionsPart numberingDefinitionsPart;

	/** Missing styles are logged once each per resolver (a w:pStyle naming a deleted style
	 *  is common in real documents, and used to log at ERROR per paragraph). */
	private final java.util.Set<String> missingLogged = java.util.concurrent.ConcurrentHashMap.newKeySet();

	private void logMissing(String styleId) {
		// no style named (a paragraph with no w:pStyle in a package with no default paragraph style) is not a
		// missing style; and the set takes no null: until 17.3.9 this threw NullPointerException there
		if (styleId == null) return;
		if (missingLogged.add(styleId)) {
			log.warn("Style definition not found: " + styleId + " (logged once)");
		}
	}


	/**
	 * A style's w:basedOn chain merged root-first, WITHOUT the document defaults,
	 * keyed by styleId (CR-015 phase 2).  These are the units every effective value is
	 * composed from, so nothing cached depends on what a caller asked for first.
	 */
	private final java.util.Map<String, PPr> chainPPr = new java.util.concurrent.ConcurrentHashMap<String, PPr>();
	private final java.util.Map<String, RPr> chainRPr = new java.util.concurrent.ConcurrentHashMap<String, RPr>();
	/** A character style's chain as it applies to a run, where it differs from chainRPr: see characterLevel. */
	private final java.util.Map<String, RPr> characterLevelRPr = new java.util.concurrent.ConcurrentHashMap<String, RPr>();

	/** Document defaults with the chain applied over them, keyed by styleId: what
	 *  getEffectivePPr(String) and getEffectiveRPr(String) return. */
	private final java.util.Map<String, PPr> effectivePPrByStyle = new java.util.concurrent.ConcurrentHashMap<String, PPr>();
	private final java.util.Map<String, RPr> effectiveRPrByStyle = new java.util.concurrent.ConcurrentHashMap<String, RPr>();

	/** The cache key for "no style" (a styles part with no default paragraph style). */
	private static final String NO_STYLE = "";

	private static String key(String styleId) {
		return styleId == null ? NO_STYLE : styleId;
	}

	/*
	 * Thread safety (CR-015 phase 3): one PropertyResolver is shared by everything that
	 * touches the package for its lifetime.  Resolution reads the styles part and writes
	 * nothing into it (the document defaults are a private copy; the heading outline level
	 * and an inherited w:numId are computed in the resolved objects, not written into the
	 * styles), so two threads computing the same entry do duplicate work and store equal
	 * values; the caches are ConcurrentHashMaps, and refresh() clears them.
	 */

	/**
	 * A resolver over the package's styles part.  Where the package has none, this constructor ADDS docx4j's default
	 * styles part to it (which states Word 365's document defaults, since 17.3.10, and Word 2010's until then;
	 * CR-103), as it always has; a reader, which mustn't
	 * change the package it reads, uses {@link MainDocumentPart#getPropertyResolver()} instead, which since 17.3.9
	 * adds nothing (CR-085 D3).
	 */
	public PropertyResolver(WordprocessingMLPackage wordMLPackage) throws Docx4JException {
		this(wordMLPackage, wordMLPackage.getMainDocumentPart().getStyleDefinitionsPart(true), false);
	}

	/** Whether this resolver is over docx4j's default styles held apart, the package having no styles part
	 *  ({@link #overDefaultStyles}).  @since 17.3.9 */
	private final boolean stylesHeldApart;

	private PropertyResolver(WordprocessingMLPackage wordMLPackage, org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart styles,
			boolean stylesHeldApart) throws Docx4JException {
		this.wordMLPackage = wordMLPackage;
		this.stylesHeldApart = stylesHeldApart;
		styleDefinitionsPart = styles;
		numberingDefinitionsPart = wordMLPackage.getMainDocumentPart().getNumberingDefinitionsPart();
		init();
	}

	/**
	 * A resolver over docx4j's default styles for a package that has no styles part, which, unlike the public constructor's, adds
	 * no styles part to it: the styles are read from a part the main document part keeps apart
	 * ({@link MainDocumentPart#getDefaultStylesHeldApart()}; WD REQ-204, for a reader). Use
	 * {@link MainDocumentPart#getPropertyResolverAddingNothing()}, which keeps one; since 17.3.9
	 * {@link MainDocumentPart#getPropertyResolver()} gives it too where the package has no styles part.
	 *
	 * <p>The part held apart has docx4j's default styles (Normal, the headings, Normal Table ..) but no
	 * {@code w:docDefaults}: a package with no styles part states no document defaults, so Word's apply
	 * ({@link org.docx4j.model.styles.DocumentDefaults}, CR-085; until 17.3.9 the resource's own, which are Word
	 * 2010's: 11 pt, 10 pt after, 1.15).</p>
	 *
	 * @since 17.3.6
	 */
	public static PropertyResolver overDefaultStyles(WordprocessingMLPackage wordMLPackage) throws Docx4JException {
		return new PropertyResolver(wordMLPackage, wordMLPackage.getMainDocumentPart().getDefaultStylesHeldApart(), true);
	}
	
	String defaultParagraphStyleId;  // "Normal" in English, but ...

	/** The styleId of the {@code w:default="1"} paragraph style, or null if the
	 *  styles part declares none.  @since 17.2.0 */
	public String getDefaultParagraphStyleId() {
		return defaultParagraphStyleId;
	}
	String defaultCharacterStyleId;
	String defaultTableStyleId;
	
	private void init() throws Docx4JException {

		/* The default styles are found by scanning the styles list, so the scans hold the lock a caller
		 * adding a style holds (Threads, above), as the resolver's other scans do.  Without it a style
		 * added while the package's shared resolver was being built threw
		 * ConcurrentModificationException here (PropertyResolverConcurrencyTest, about 1 run in 6,
		 * 2026-12-13).  @since 17.3.9 */
		org.docx4j.wml.Styles declared = this.styleDefinitionsPart.getJaxbElement();
		Object lock = declared == null ? new Object() : declared.getStyle();
		synchronized (lock) {
			try {
				defaultParagraphStyleId = this.styleDefinitionsPart.getDefaultParagraphStyle().getStyleId();
			} catch (NullPointerException npe) {
				log.warn("No default paragraph style!!");
			}
			// the declared default character style, else the id StyleDefinitionsPart gives the one it would
			// make: not getDefaultCharacterStyle(), which adds that style to a styles part that has none, so that
			// resolving changes nothing in the package (REQ-204: the text model and its inspector, CR-050)
			if (declared != null) for (Style s : declared.getStyle()) {
				if (s.isDefault() && "character".equals(s.getType())) {
					defaultCharacterStyleId = s.getStyleId();
					break;
				}
			}
			if (defaultCharacterStyleId == null) defaultCharacterStyleId = "DefaultParagraphFont";
			Style defaultTableStyle = this.styleDefinitionsPart.getDefaultTableStyle();
			defaultTableStyleId = defaultTableStyle == null ? null : defaultTableStyle.getStyleId();
		}

		// [MS-DOCX] overrideTableStyleFontSizeAndJustification: see tableStyleSizeJcException
		CompatibilityOptions compat = CompatibilityOptions.of(wordMLPackage);
		tableStyleSizeJcException = compat.mode() < 15
				&& !compat.setting("overrideTableStyleFontSizeAndJustification", false);

		// Initialise styles
		styles = (org.docx4j.wml.Styles)styleDefinitionsPart.getJaxbElement();	
		initialiseLiveStyles();		
		
		// The document defaults: what w:docDefaults states, and Word's own where an element is absent
		// (CR-085; the rule is DocumentDefaults').  Copies: the resolver's defaults are its own, so nothing
		// below writes into the styles part (until 17.2.0 the w:sz 20 default went into the part, and a docx
		// saved after an export carried it)
		org.docx4j.model.styles.DocumentDefaults defaults = org.docx4j.model.styles.DocumentDefaults.of(styles);
		documentDefaultPPr = defaults.getPPr();
		documentDefaultRPr = defaults.getRPr();
		if (log.isDebugEnabled()) {
			log.debug("document defaults: rPrDefault " + (defaults.statesRunDefaults() ? "stated" : "absent (Word's)")
					+ ", pPrDefault " + (defaults.statesParagraphDefaults() ? "stated" : "absent (Word's)"));
		}

		docDefaultsStateSize = documentDefaultRPr.getSz() != null;
		if (documentDefaultRPr.getSz()==null) {
			// Make Word's default explicit: 10pt where nothing states a size (measured, CR-015
			// probe styles-no-size-anywhere: identical to an explicit 10pt run)
			HpsMeasure sz20 = new HpsMeasure(); 
			sz20.setVal(BigInteger.valueOf(20));
			documentDefaultRPr.setSz(sz20);
		}
	}

	/** The default paragraph style's effective pPr (document defaults included), as
	 *  getEffectivePPr(String) gives it. */
	public PPr getResolvedDefaultParagraphStyle() {
		try {
			return getEffectivePPr(defaultParagraphStyleId);
		} catch (CyclicStylesException e) {
			log.error(e.getMessage(), e);
			return null;
		}
	}

	/**
	 * The table style which applies, merged root-first down its w:basedOn chain, then the
	 * table's own w:tblPr over it.
	 *
	 * <p>Word goes by the style's <em>name</em> (measured, CR-030 probes T1, T2 and T7).  A
	 * style named "Normal Table" is Word's built-in Normal Table (w:tblInd 0; cell margins 108
	 * twips left and right, 0 top and bottom), whatever its own definition says and whether
	 * or not it is the document's default: the built-in stands in for it, and the walk up
	 * the chain ends there.  Every other style applies as written, with nothing beneath it:
	 * a chain which reaches no style so named starts from nothing, so a table style with no
	 * w:basedOn has no cell margin at all (CR-015 probe styles-table-default), and the
	 * document's default table style, where it is named otherwise, applies as written to a
	 * table naming no style (T7: its margins of 300, or none).  A table whose w:tblStyle names
	 * no table style (one missing, or of another type) names none, and takes the default table
	 * style ({@link #getTableStyleIdOf(TblPr)}; until 17.3.8 a missing one took the built-in
	 * whatever the default).  The built-in stands in where the document has no default table
	 * style - unless the package has no built-in Normal Table (no table style of that name which
	 * isn't custom, or no styles part), where the
	 * cell margins are 10 twips left and right, not the built-in's 108: Word's save of such a
	 * package writes w:tblCellMar left and right 10, and its PDF has the text 0.74 pt inside a
	 * 0.5 pt border, where a default table style named Normal Table, even an empty one, gives
	 * 108 (measured, CR-085 round word-defaults-2, wdd22 to wdd36, and CR-089's rounds; until
	 * 17.3.9 the built-in's 108).
	 * (Until 17.3.1 the built-in was decided by the default table style's <em>id</em>; until
	 * 17.2.0 a style-less table got an empty w:tblPr and the table writers put 108 on every
	 * table.)</p>
	 *
	 * <p>The chain is {@link #getTableStyleChain(String)}'s, copied: its cache is shared.</p>
	 *
	 * @param tblPr the table's own w:tblPr; may be null
	 * @return a new Style each call, with a non-null w:tblPr
	 */
	public Style getEffectiveTableStyle(TblPr tblPr) throws CyclicStylesException {

		String styleId = getTableStyleIdOf(tblPr);
		log.debug(styleId == null ? "No table style specified" : "Table style: " + styleId);

		Style result = !builtInTableNormalUnderlies(styleId) ? emptyTableStyle()
				: packageHasNoBuiltInNormalTable() ? withoutTableStyles() : builtInTableNormal();
		Style chain = getTableStyleChain(styleId);
		if (chain != NO_TABLE_STYLE) {
			StyleUtil.apply((Style)XmlUtils.deepCopy(chain), result);
		}
		if (tblPr != null) {
			result.setTblPr(StyleUtil.apply(tblPr, result.getTblPr()));
		}
		if (result.getTblPr() == null) {
			result.setTblPr(Context.getWmlObjectFactory().createCTTblPrBase());
		}
		return result;
	}

	/**
	 * Whether Word's built-in Normal Table underlies a table - the flag
	 * {@link #getEffectiveTableStyle(TblPr)} decides by: the table's style chain (its own
	 * w:tblStyle, else the default table style) reaches a style <em>named</em> "Normal
	 * Table", or the style is missing, or there is none.  Exposed for the parity harnesses,
	 * which otherwise infer it from the cell margins.  Since 17.3.1 decided by name (CR-030
	 * T2, T7); the method keeps its name from when it was decided by the default style's id.
	 * @param tblPr the table's own w:tblPr; may be null
	 * @since 17.2.0
	 */
	public boolean reachesDefaultTableStyle(TblPr tblPr) throws CyclicStylesException {
		return builtInTableNormalUnderlies(getTableStyleIdOf(tblPr));
	}

	private boolean builtInTableNormalUnderlies(String styleId) throws CyclicStylesException {
		if (styleId == null) return true;
		List<Style> chain = ancestry(styleId);
		if (chain.isEmpty()) return true;
		for (Style s : chain) {
			if (isNamedNormalTable(s)) return true;
		}
		return false;
	}

	/** Word's built-in Normal Table, as a style: what it applies whatever the document's own definition says. */
	private Style builtInTableNormal() {
		org.docx4j.wml.ObjectFactory f = Context.getWmlObjectFactory();
		Style s = emptyTableStyle();
		s.setStyleId(defaultTableStyleId == null ? "TableNormal" : defaultTableStyleId);
		Style.Name name = f.createStyleName();
		name.setVal("Normal Table");
		s.setName(name);
		CTTblPrBase tblPr = s.getTblPr();
		tblPr.setTblInd(twips(0));
		org.docx4j.wml.CTTblCellMar mar = f.createCTTblCellMar();
		mar.setTop(twips(0));
		mar.setLeft(twips(WORD_DEFAULT_CELL_MARGIN_TWIPS));
		mar.setBottom(twips(0));
		mar.setRight(twips(WORD_DEFAULT_CELL_MARGIN_TWIPS));
		tblPr.setTblCellMar(mar);
		return s;
	}

	/**
	 * What underlies a table which names no style in a package with no built-in Normal Table: as the built-in,
	 * but with left and right cell margins of 10 twips (see {@link #getEffectiveTableStyle(TblPr)}).
	 */
	private Style withoutTableStyles() {
		Style s = builtInTableNormal();
		org.docx4j.wml.CTTblCellMar mar = s.getTblPr().getTblCellMar();
		mar.setLeft(twips(WORD_CELL_MARGIN_WITHOUT_TABLE_STYLES_TWIPS));
		mar.setRight(twips(WORD_CELL_MARGIN_WITHOUT_TABLE_STYLES_TWIPS));
		return s;
	}

	/** 10 twips (0.5pt): the left and right cell margin Word gives a table in a package which has no table
	 *  style at all, or no styles part (CR-085). @since 17.3.9 */
	public static final int WORD_CELL_MARGIN_WITHOUT_TABLE_STYLES_TWIPS = 10;

	/** Whether a table style Word reads as its built-in Normal Table ({@link #isBuiltInNormalTable}) was in the
	 *  styles part at the last scan (scanStyles). */
	private volatile boolean builtInNormalTableSeen;

	/**
	 * Whether the package has no built-in Normal Table: no styles part (this resolver being over docx4j's default
	 * styles held apart, whose table styles are not the package's), or a styles part with no table style named
	 * "Normal Table" which isn't custom.  A table which names no table style, in a package with no default table
	 * style, then has cell margins of 10 twips: with no table style at all (rounds word-defaults-2 and
	 * word-defaults), and with a table style which is neither the default nor Normal Table (wps04, round
	 * style-fallbacks: the text at 72.72).  A style added since the last scan is seen.
	 */
	private boolean packageHasNoBuiltInNormalTable() {
		if (stylesHeldApart) return true;
		java.util.List<org.docx4j.wml.Style> list = styles.getStyle();
		if (list.size() != scannedStyleCount) {
			synchronized (list) {
				if (list.size() != scannedStyleCount) scanStyles();
			}
		}
		return !builtInNormalTableSeen;
	}

	/** 108 twips (0.08in): the left and right cell margin of Word's built-in Normal Table. @since 17.2.0 */
	public static final int WORD_DEFAULT_CELL_MARGIN_TWIPS = 108;

	private static org.docx4j.wml.TblWidth twips(int w) {
		org.docx4j.wml.TblWidth width = Context.getWmlObjectFactory().createTblWidth();
		width.setType("dxa");
		width.setW(BigInteger.valueOf(w));
		return width;
	}

	private static Style emptyTableStyle() {
		Style s = Context.getWmlObjectFactory().createStyle();
		s.setType("table");
		s.setTblPr(Context.getWmlObjectFactory().createCTTblPrBase());
		return s;
	}

	/**
	 * The style and the styles it is in effect based on, root first (the base of the chain at index
	 * 0, the style itself last); empty for a null or missing styleId.
	 *
	 * <p>"In effect": as Word has the styles once it has loaded them ({@link BasedOnChains}).  A
	 * w:basedOn chain is followed for 23 levels from its root, and a style which would be a level
	 * deeper is based on the default style of its type instead, so the list is never longer than 23.
	 * Until 17.3.8 it was the style and the nearest 32 styles of its raw chain.  A chain of 23 levels
	 * or fewer is as it was.</p>
	 *
	 * <p>A cycle of w:basedOn is reported (and thrown, if
	 * docx4j.openpackaging.exceptions.CyclicStylesException.throw says so), and broken at the one of
	 * its styles which comes first in the styles part, so the list for a style is the same whichever
	 * style was asked for first (until 17.3.8 it was broken where the walk from the style asked for
	 * met it).</p>
	 *
	 * One walk serves paragraph, run and table resolution (until 17.2.0 each had its own).
	 * Public since 17.2.0 for the parity harnesses; the styles are the live ones, read them.
	 */
	public List<Style> ancestry(String styleId) throws CyclicStylesException {
		List<Style> leafFirst = new ArrayList<Style>();
		if (styleId != null) {
			if (getLiveStyle(styleId) == null) {
				// "DocDefaults" is StyleTree's virtual style for the document defaults, which
				// this resolver applies itself; anything else is a reference to nothing
				if (!"DocDefaults".equals(styleId)) logMissing(styleId);
			} else {
				BasedOnChains chains = basedOnChains();
				leafFirst = chains.chain(styleId);
				Style root = leafFirst.get(leafFirst.size() - 1);
				if (chains.inCycle(styleId)) {
					// reported as it always was: a warning, and the exception where the properties ask for it
					StyleUtil.isCyclic(root.getStyleId(), Collections.singletonList(root.getStyleId()), log);
				} else if (root.getBasedOn() != null && root.getBasedOn().getVal() != null
						&& chains.effectiveBase(root.getStyleId()) == null
						&& getLiveStyle(root.getBasedOn().getVal()) == null
						&& !"DocDefaults".equals(root.getBasedOn().getVal())) {
					logMissing(root.getBasedOn().getVal()); // the root is based on a style which doesn't exist
				}
			}
		}
		Collections.reverse(leafFirst);
		return leafFirst;
	}

	/*
	 * The resolution order (ECMA-376 17.7.2), as composed here since CR-015 phase 2:
	 *
	 *   effectivePPr(direct)       = docDefaults.pPr + chainPPr(styleOf(direct)) + direct
	 *   effectiveRPr(direct, pPr)  = docDefaults.rPr + chainRPr(styleOf(pPr)) + chainRPr(direct.rStyle) + direct
	 *   paragraphMarkRPr(pPr)      = docDefaults.rPr + chainRPr(styleOf(pPr)) + pPr.rPr
	 *
	 * where styleOf(pPr) is the paragraph's w:pStyle if it names a style that exists, else
	 * the w:default="1" paragraph style (Word writes no w:pStyle for it, and treats a
	 * missing style as it; measured, probe styles-default-pstyle), and chainPPr/chainRPr
	 * are a style's w:basedOn chain merged root-first without the document defaults,
	 * cached per styleId.  Table styles are not applied here: the resolver is handed a
	 * w:pPr and does not know the table (ParagraphStylesInTableFix carries them for the
	 * exporters; see CR-015 "Layering").
	 */

	/**
	 * Follow the resolution rules to return the
	 * paragraph properties which actually apply,
	 * given this pPr element (on a w:p).
	 * 
	 * Note 1:  the properties are not the definition
	 * of any style name returned.
	 * Note 2:  run properties are not resolved 
	 * or returned by this method.
	 * 
	 * What is returned is a live object.  If you
	 * want to change it, you should clone it first!
	 *  
	 * @param expressPPr
	 * @return
	 * @throws CyclicStylesException 
	 */
	public PPr getEffectivePPr(PPr expressPPr) throws CyclicStylesException {
		
		PPr resolvedPPr = getEffectivePPr(paragraphStyleOf(expressPPr));

		//	Finally, we apply direct formatting (paragraph properties not from styles)
		if (hasDirectPPrFormatting(expressPPr) ) {
			PPr effectivePPr = (PPr)XmlUtils.deepCopy(resolvedPPr);
			applyPPr(expressPPr, effectivePPr);
			return effectivePPr;
		} else {
			return resolvedPPr;
		}
	}

	/**
	 * Follow the resolution rules to return the
	 * paragraph properties which actually apply,
	 * given this paragraph style (document defaults included).
	 * 
	 * A styleId naming no style resolves as the default paragraph style does
	 * (since 17.2.0; used to return null).
	 * 
	 * What is returned is a live object.  If you
	 * want to change it, you should clone it first!
	 *  
	 * @param styleId
	 * @return
	 * @throws CyclicStylesException 
	 */
	public PPr getEffectivePPr(String styleId) throws CyclicStylesException {
		
		String existing = existingParagraphStyle(styleId);
		PPr resolved = effectivePPrByStyle.get(key(existing));
		if (resolved!=null) {
			return resolved;
		}
		resolved = (PPr)XmlUtils.deepCopy(documentDefaultPPr);
		applyPPr(chainPPr(existing), resolved);
		effectivePPrByStyle.put(key(existing), resolved);
		return resolved;
	}

	/**
	 * The run properties which apply to a run, given its own rPr and the pPr of the
	 * paragraph it is in: document defaults, the paragraph style's run properties, the
	 * run's character style, then its direct formatting.  The paragraph mark's rPr
	 * (pPr/rPr) is never applied to a run; for the mark itself see
	 * {@link #getEffectiveParagraphMarkRPr(PPr)}.  (Until 17.2.0 a run with no rPr in a
	 * paragraph naming no style got the mark's formatting, and a paragraph naming no
	 * style - which is how Word writes the default style - got no paragraph-style run
	 * properties at all.)
	 * 
	 * @param expressRPr the run's own w:rPr, or null
	 * @param pPr the paragraph's own w:pPr, or null
	 * @return a new object each call
	 * @throws CyclicStylesException 
	 */
	public RPr getEffectiveRPr(RPr expressRPr, PPr pPr) throws CyclicStylesException {

		RPr effectiveRPr = (RPr)XmlUtils.deepCopy(documentDefaultRPr);
		applyRPr(chainRPr(paragraphStyleOf(pPr)), effectiveRPr);
		applyCharacterStyleAndDirect(expressRPr, effectiveRPr);
		return effectiveRPr;
	}

	/**
	 * The run properties of the paragraph mark: document defaults, the paragraph style's
	 * run properties, then the pPr's own rPr.  What sizes an empty paragraph, and what a
	 * list label starts from.
	 * 
	 * @since 17.2.0
	 */
	public RPr getEffectiveParagraphMarkRPr(PPr pPr) throws CyclicStylesException {

		RPr effectiveRPr = (RPr)XmlUtils.deepCopy(documentDefaultRPr);
		applyRPr(chainRPr(paragraphStyleOf(pPr)), effectiveRPr);
		if (pPr!=null && pPr.getRPr()!=null) {
			applyMarkRPr(pPr.getRPr(), effectiveRPr);
		}
		return effectiveRPr;
	}

	/**
	 * The paragraph mark's character style (w:pPr/w:rPr/w:rStyle) as a level over what is
	 * beneath it, then the mark's direct formatting: the order {@link #applyCharacterStyleAndDirect}
	 * gives a run.  (Until 17.3.2 the mark's w:rStyle was copied as an attribute and never
	 * resolved, so an empty paragraph whose mark named a 9pt character style was laid at its
	 * paragraph style's 12pt: 13.8pt a line against Word's 10.3 - corpus 9698, where a table
	 * cell's trailing empties then spilt onto the next page, 87 lines.)
	 * @since 17.3.2
	 */
	private void applyMarkRPr(ParaRPr mark, RPr effectiveRPr) throws CyclicStylesException {
		if (mark == null) return;
		if (mark.getRStyle() != null && mark.getRStyle().getVal() != null) {
			String runStyleId = mark.getRStyle().getVal();
			if (getLiveStyle(runStyleId) == null) {
				logMissing(runStyleId);
			} else {
				StyleUtil.applyStyleLevel(characterLevel(runStyleId), effectiveRPr, documentDefaultRPr);
			}
		}
		applyRPr(mark, effectiveRPr);
	}

	/**
	 * Return effective rPr, as follows: Starting with the rPr from the pStyle, 
	 * apply character style (if any) specified on the run,
	 * then any other direct (ad-hoc) run formatting.
	 * 
	 * @param expressRPr
	 * @param rPrFromPStyle should be rPr from the paragraph style (as opposed to rPr in the direct pPr, which is only relevant to the paragraph mark)
	 * @return
	 * @throws CyclicStylesException 
	 * @deprecated since 17.2.0: {@link #getEffectiveRPr(RPr, PPr)} composes the paragraph style itself
	 */
	@Deprecated
	public RPr getEffectiveRPrUsingPStyleRPr(RPr expressRPr, RPr rPrFromPStyle) throws CyclicStylesException {
		
		RPr effectiveRPr = (RPr)XmlUtils.deepCopy(documentDefaultRPr);
		if (rPrFromPStyle!=null) {
			applyRPr(rPrFromPStyle, effectiveRPr);
		}		
		applyCharacterStyleAndDirect(expressRPr, effectiveRPr);
		return effectiveRPr;
	}

	/**
	 * The character style's chain (the style it names, if it exists), then the direct
	 * formatting.
	 *
	 * <p>The character style is a <b>level</b> of the style hierarchy over the paragraph's,
	 * so its toggle properties are XORed with what is beneath rather than overriding it
	 * (ECMA-376-1 &#xa7;17.7.3, quoted in {@link StyleUtil#applyStyleLevel}).  The direct
	 * formatting after it is not a level: an explicit value there is used as it stands.</p>
	 */
	private void applyCharacterStyleAndDirect(RPr expressRPr, RPr effectiveRPr) throws CyclicStylesException {

		if (expressRPr != null && expressRPr.getRStyle() != null && expressRPr.getRStyle().getVal() != null) {
			String runStyleId = expressRPr.getRStyle().getVal();
			if (getLiveStyle(runStyleId) == null) {
				logMissing(runStyleId);
			} else {
				StyleUtil.applyStyleLevel(characterLevel(runStyleId), effectiveRPr, documentDefaultRPr);
			}
		}
		if (hasDirectRPrFormatting(expressRPr) ) {			
			applyRPr(expressRPr, effectiveRPr);
		} 
	}

	/**
	 * The run properties a style resolves to on its own: document defaults, then its
	 * w:basedOn chain.  For a paragraph style, the run properties of its paragraphs
	 * (the fo:block's); for a character style, what it contributes with nothing under it.
	 * 
	 * What is returned is a live object.  If you want to change it, clone it first.
	 * 
	 * @param styleId
	 * @return
	 * @throws CyclicStylesException 
	 */
	public RPr getEffectiveRPr(String styleId) throws CyclicStylesException {

		RPr resolved = effectiveRPrByStyle.get(key(styleId));
		if (resolved!=null) {
			return resolved;
		}
		Style s = getLiveStyle(styleId);
		if (s==null) {
			logMissing(styleId);
			return null;
		}
		resolved = (RPr)XmlUtils.deepCopy(documentDefaultRPr);
		applyRPr(chainRPr(styleId), resolved);
		effectiveRPrByStyle.put(key(styleId), resolved);
		return resolved;
	}
	
	/**
	 * The run properties which apply to a run outside any paragraph: document
	 * defaults, the default paragraph style's run properties, the character style the
	 * rPr names, then its direct formatting.  A new object each call.
	 * 
	 * @param directRPr
	 * @return
	 * @throws CyclicStylesException 
	 * @since 11.5.12
	 */
	public RPr getEffectiveRPr(RPr directRPr) throws CyclicStylesException {
		
		return getEffectiveRPr(directRPr, (PPr)null);
	}
	
	/**
	 * apply the rPr in the stack of styles, optionally including documentDefaultRPr
	 * (its rFonts, sz/szCs and lang).  Computed on each call.
	 * 
	 * @param styleId
	 * @return
	 * @throws CyclicStylesException 
	 * @since 8.2.4
	 * @deprecated since 17.2.0: the flags existed to keep the document defaults from
	 * overriding the paragraph style's when a character style was applied over it, which
	 * {@link #getEffectiveRPr(RPr, PPr)} now composes correctly; and the result used to be
	 * cached under the styleId alone, so it depended on which caller came first.
	 */
	@Deprecated
	public RPr getEffectiveRPr(String styleId, 
			boolean applyDocDefaultsRFonts, boolean applyDocDefaultsSz,
			boolean applyDocDefaultsLang) throws CyclicStylesException {

		Style s = getLiveStyle(styleId);
		if (s==null) {
			logMissing(styleId);
			return null;
		}
		RPr resolvedRPr = factory.createRPr();
		if (applyDocDefaultsRFonts) {
			resolvedRPr.setRFonts(this.documentDefaultRPr.getRFonts());
		}
		if (applyDocDefaultsSz) {
			resolvedRPr.setSz(this.documentDefaultRPr.getSz());
			resolvedRPr.setSzCs(this.documentDefaultRPr.getSzCs());
		}
		if (applyDocDefaultsLang) {
			resolvedRPr.setLang(this.documentDefaultRPr.getLang());
		}
		applyRPr(chainRPr(styleId), resolvedRPr);
		return resolvedRPr;
	}

	// ---------------------------------------------------------------- colours (CR-034)

	private volatile ThemeColors themeColors;

	/**
	 * The document's theme colours: its theme part (or the theme docx4j supplies where it has
	 * none, {@code docx4j.fonts.defaultTheme}) and the settings' {@code w:clrSchemeMapping}.
	 * Read once per {@link #refresh()}.
	 *
	 * @since 17.3.3
	 */
	public ThemeColors getThemeColors() {
		ThemeColors tc = themeColors;
		if (tc == null) {
			tc = ThemeColors.of(wordMLPackage);
			themeColors = tc;
		}
		return tc;
	}

	/**
	 * The colour Word draws for a run's {@code w:color}: its theme reference where it has one
	 * (the value beside it is a cache), else its value.
	 *
	 * @return null for automatic: the caller's default (black text, as a rule)
	 * @since 17.3.3
	 */
	public ResolvedColor resolveColor(Color color) {
		return WordColors.of(color, getThemeColors());
	}

	/** A border's colour, as {@link #resolveColor(Color)}; null for automatic.  @since 17.3.3 */
	public ResolvedColor resolveColor(CTBorder border) {
		return WordColors.of(border, getThemeColors());
	}

	/** An underline's colour, as {@link #resolveColor(Color)}; null for automatic (the text's).  @since 17.3.3 */
	public ResolvedColor resolveColor(U u) {
		return WordColors.of(u, getThemeColors());
	}

	/** A shading's fill ({@code w:fill}, {@code w:themeFill}); null for automatic.  @since 17.3.3 */
	public ResolvedColor resolveFill(CTShd shd) {
		return WordColors.fill(shd, getThemeColors());
	}

	/** A shading's pattern colour ({@code w:color}, {@code w:themeColor}); null for automatic.  @since 17.3.3 */
	public ResolvedColor resolvePatternColor(CTShd shd) {
		return WordColors.pattern(shd, getThemeColors());
	}

	// ---------------------------------------------------------------- the table context (CR-030)

	/** The package, for its settings (the [MS-DOCX] exception below).  @since 17.3.1 */
	private final WordprocessingMLPackage wordMLPackage;

	/**
	 * Whether [MS-DOCX]'s {@code overrideTableStyleFontSizeAndJustification} exception applies
	 * to this document: a default paragraph style's 12pt does not override the table style's
	 * size, nor its left justification the table style's, for paragraphs in tables.  Measured
	 * with Word 365 (CR-030 probes T5 and T6): it applies below compatibility mode 15 (a
	 * document stating no compatibilityMode is mode 12) where the setting is not on, and never
	 * in mode 15, where Word ignores a stated 0 and re-saves it as 1.  Read once per
	 * {@link #refresh()}.  @since 17.3.1
	 */
	private volatile boolean tableStyleSizeJcException;

	/** Whether the document defaults state a size, rather than the 10pt the
	 *  resolver makes explicit where they do not: the size exception takes the document
	 *  defaults' size only where they state one.  Word's defaults, which stand where the
	 *  package has no w:rPrDefault (CR-085), state 12pt, and count as stated: Word's save
	 *  writes them as the w:docDefaults (not measured under the size exception).
	 *  Read once per {@link #refresh()}.
	 *  @since 17.3.1 */
	private volatile boolean docDefaultsStateSize;

	/** Each table style's w:basedOn chain merged, by id; styles only, so refresh() clears it. */
	private final java.util.Map<String, Style> tableStyleChains = new java.util.concurrent.ConcurrentHashMap<String, Style>();

	/** A paragraph style composed over a table level, document defaults included; by
	 *  (paragraph style, table level).  What getEffectivePPr/getEffectiveRPr with a context
	 *  start from, as getEffectivePPr(String) is what they start from without one. */
	private final java.util.Map<Composition, PPr> composedPPr = new java.util.concurrent.ConcurrentHashMap<Composition, PPr>();
	private final java.util.Map<Composition, RPr> composedRPr = new java.util.concurrent.ConcurrentHashMap<Composition, RPr>();

	/** The cache key of a composition: a structured tuple, never a joined string (CR-030 D8). */
	private static final class Composition {
		final String styleId;
		final CellContext.Key table;
		Composition(String styleId, CellContext.Key table) {
			this.styleId = styleId;
			this.table = table;
		}
		@Override
		public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Composition)) return false;
			Composition c = (Composition) o;
			return (styleId == null ? c.styleId == null : styleId.equals(c.styleId)) && table.equals(c.table);
		}
		@Override
		public int hashCode() {
			return 31 * (styleId == null ? 0 : styleId.hashCode()) + table.hashCode();
		}
	}

	/** An empty table style: what a table with no style to apply contributes. */
	private static final Style NO_TABLE_STYLE = Context.getWmlObjectFactory().createStyle();

	/**
	 * Whether [MS-DOCX]'s overrideTableStyleFontSizeAndJustification exception applies to this
	 * document (below compatibility mode 15, the setting not on; measured, CR-030 T5 and T6).
	 * @since 17.3.1
	 */
	public boolean appliesTableStyleSizeJcException() {
		return tableStyleSizeJcException;
	}

	// ------------------------------------------------ synthetic style names (CR-030 phase 2)

	/**
	 * What a synthetic paragraph style stands for: a paragraph style composed over a table
	 * level.  Kept across {@link #refresh()}: the ids are written into the document.
	 */
	private static final class Synthetic {
		final String sourceStyleId;
		final CellContext context;
		Synthetic(String sourceStyleId, CellContext context) {
			this.sourceStyleId = sourceStyleId;
			this.context = context;
		}
	}

	private final java.util.Map<String, Synthetic> synthetics = new java.util.concurrent.ConcurrentHashMap<String, Synthetic>();
	private final java.util.Map<Composition, String> syntheticIds = new java.util.concurrent.ConcurrentHashMap<Composition, String>();

	/**
	 * The id of the synthetic paragraph style which stands for a paragraph style in a table
	 * cell's context: named as ParagraphStylesInTableFix has named them since 17.2.0
	 * ({@code <paragraph style>-<table style>[-<conditions>]-BR}), and distinct where that
	 * name is taken by another (paragraph style, table level), or by a style of the
	 * document: style ids may contain the hyphens the name is joined with, so a name alone
	 * is ambiguous (CR-030 D8).  The same pair always gets the same id.
	 *
	 * <p>For the outputs which name styles (HTML's CSS classes; the FO XSLT pathway, which
	 * resolves a paragraph by its w:pStyle alone).  {@link #syntheticStyle(String)} gives the
	 * style itself and {@link #sourceStyleOf(String)} the paragraph style it stands for.</p>
	 *
	 * @param paragraphStyleId the paragraph's w:pStyle (or null for none); a missing style is
	 *        the default paragraph style, as everywhere in resolution, and a synthetic id
	 *        stands for its source
	 * @param cellContext the paragraph's context; it must name a table style
	 * @since 17.3.1
	 */
	public synchronized String styleIdFor(String paragraphStyleId, CellContext cellContext) {
		String source = existingParagraphStyle(sourceStyleOf(paragraphStyleId));
		Composition key = new Composition(source, cellContext.getKey());
		String id = syntheticIds.get(key);
		if (id != null) return id;

		String tableStyle = cellContext.getTableStyleId();
		String conditions = org.docx4j.model.table.TableStyleConditions.key(cellContext.getKey().getConditions());
		String name = source + "-" + tableStyle + (conditions.length() > 0 ? "-" + conditions : "");
		if (!(tableStyle != null && tableStyle.endsWith("-BR") && conditions.length() == 0)) {
			name = name + "-BR";
		}
		id = name;
		for (int n = 2; synthetics.containsKey(id) || getLiveStyle(id) != null; n++) {
			id = name + "-" + n;
		}
		synthetics.put(id, new Synthetic(source, cellContext));
		syntheticIds.put(key, id);
		return id;
	}

	/**
	 * The synthetic paragraph style an id from {@link #styleIdFor} names: a paragraph style
	 * with no w:basedOn whose w:pPr and w:rPr are what the resolver composes for its
	 * (paragraph style, table level), document defaults included, so that resolving it the
	 * plain way gives the in-context answer (CR-030 decision 7).  A new object each call; null
	 * for an id which is not one.
	 * @since 17.3.1
	 */
	public Style syntheticStyle(String id) throws CyclicStylesException {
		Synthetic synthetic = synthetics.get(id);
		if (synthetic == null) return null;
		Style style = Context.getWmlObjectFactory().createStyle();
		style.setType("paragraph");
		style.setStyleId(id);
		Style.Name name = Context.getWmlObjectFactory().createStyleName();
		name.setVal(id);
		style.setName(name);
		if (composes(synthetic.context)) {
			style.setPPr((PPr)XmlUtils.deepCopy(composedPPr(synthetic.sourceStyleId, synthetic.context)));
			style.setRPr((RPr)XmlUtils.deepCopy(composedRPr(synthetic.sourceStyleId, synthetic.context)));
		} else {
			style.setPPr((PPr)XmlUtils.deepCopy(getEffectivePPr(synthetic.sourceStyleId)));
			RPr rPr = synthetic.sourceStyleId == null ? null : getEffectiveRPr(synthetic.sourceStyleId);
			style.setRPr(rPr == null ? (RPr)XmlUtils.deepCopy(documentDefaultRPr) : (RPr)XmlUtils.deepCopy(rPr));
		}
		return style;
	}

	/**
	 * The paragraph style a synthetic style id from {@link #styleIdFor} stands for; any
	 * other id unchanged.  For code which reads a paragraph's w:pStyle and needs the
	 * document's own style: numbering (a level linked to a style), STYLEREF, contextual
	 * spacing (CR-030 D1, D7).
	 * @since 17.3.1
	 */
	public String sourceStyleOf(String styleId) {
		if (styleId == null) return null;
		Synthetic synthetic = synthetics.get(styleId);
		return synthetic == null ? styleId : synthetic.sourceStyleId;
	}

	/**
	 * The id of the table style a table resolves to: its own {@code w:tblStyle}, where that
	 * names a table style, else the document's {@code w:default} table style, whatever its
	 * name.  (Whether that style contributes anything is {@link #getTableStyleChain(String)}'s
	 * question.)
	 *
	 * <p>A {@code w:tblStyle} naming no table style - a style the styles part doesn't hold, or
	 * a character, paragraph or numbering style - is read as naming none, as Word reads it: the
	 * table takes the default table style, and Word's save names that style in its place
	 * (measured, CR-089 round cr089-ag1: a character style, the character half of a linked
	 * pair, the default character style, Normal, another paragraph style, a numbering style and
	 * a missing id, each drawn as the table naming none).  Until 17.3.8 a style of another type
	 * threw from {@link StyleUtil#apply(Style, Style)} where it held properties, which lost the
	 * table (17.3.7: silently), and a missing one took the built-in Normal Table.</p>
	 *
	 * @param tblPr the table's own w:tblPr; may be null
	 * @return the id, or null where the table names no table style and the document has no
	 *         default
	 * @since 17.3.1
	 */
	public String getTableStyleIdOf(TblPr tblPr) {
		if (tblPr != null && tblPr.getTblStyle() != null) {
			String id = tblPr.getTblStyle().getVal();
			if (namesTableStyle(id)) return id;
			if (notTableStyleLogged.add(id)) {
				log.warn("w:tblStyle " + id + " names no table style; read as the default table style, as Word reads it (logged once)");
			}
		}
		return defaultTableStyleId;
	}

	/**
	 * Whether a table's {@code w:tblStyle} of this id names a table style: one the styles part
	 * holds, of {@code w:type="table"} (a style with no {@code w:type} is a paragraph style).
	 * @since 17.3.8
	 */
	public boolean namesTableStyle(String styleId) {
		Style s = getLiveStyle(styleId);
		return s != null && "table".equals(s.getType());
	}

	/** The ids {@link #getTableStyleIdOf(TblPr)} has read as naming no table style, so as to log each once. */
	private final java.util.Set<String> notTableStyleLogged = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

	/**
	 * A table style's {@code w:basedOn} chain merged root-first, conditional formats merged
	 * per condition ({@link StyleUtil#apply(Style, Style)}), as it gives the paragraphs of its
	 * tables their text formatting.  Word goes by the style's <em>name</em>: a style named
	 * "Normal Table" is Word's built-in, which gives text nothing whatever its own definition
	 * says, so the walk up the chain ends below it; every other style applies as written, the
	 * default table style included (measured, CR-030 probes T1, T2 and T7).
	 *
	 * <p>Cached per id, and shared: read it, do not change it.  An empty style for null, for a
	 * missing style, and for a chain which is "Normal Table" all the way down.</p>
	 *
	 * @throws RuntimeException wrapping a CyclicStylesException, where
	 *         docx4j.openpackaging.exceptions.CyclicStylesException.throw asks for one
	 * @since 17.3.1
	 */
	public Style getTableStyleChain(String styleId) {
		if (styleId == null) return NO_TABLE_STYLE;
		Style cached = tableStyleChains.get(styleId);
		if (cached != null) return cached;
		List<Style> chain;
		try {
			chain = ancestry(styleId);
		} catch (CyclicStylesException e) {
			throw new RuntimeException(e);
		}
		int start = 0;
		for (int i = chain.size() - 1; i >= 0; i--) {
			if (isNamedNormalTable(chain.get(i))) {
				start = i + 1;
				break;
			}
		}
		Style merged = null;
		for (int i = start; i < chain.size(); i++) {
			merged = StyleUtil.apply(chain.get(i), merged);
		}
		if (merged == null) merged = NO_TABLE_STYLE;
		tableStyleChains.put(styleId, merged);
		return merged;
	}

	private static boolean isNamedNormalTable(Style s) {
		return isBuiltInNormalTable(s);
	}

	/**
	 * Whether Word reads this style as its built-in Normal Table, which stands in for whatever the style states:
	 * it is named "Normal Table" and is not {@code w:customStyle="1"}.  A custom style of that name is a style like
	 * any other, and applies as written, whether it is the default (measured: stating margins of 0, the cell's text
	 * is at 72.48; stating 300, at 87.36) or the table names it (72.48), where the built-in gives 108 whatever it
	 * states (77.76), with no {@code w:customStyle} or with {@code w:customStyle="0"} (Word for Mac, round
	 * style-fallbacks, wcs01 to wcs07; CR-085 phase 1b).  Until 17.3.9 the name alone decided.
	 *
	 * @since 17.3.9
	 */
	public static boolean isBuiltInNormalTable(Style s) {
		// Google Docs (Nov 2014) writes table styles without a w:name
		return s != null && s.getName() != null && "Normal Table".equals(s.getName().getVal()) && !s.isCustomStyle();
	}

	/**
	 * The context of a table, for the paragraphs in it: build one per table and hold it while
	 * walking the table (the resolver keeps none, since it reads the table's content).
	 * @since 17.3.1
	 */
	public TableContext tableContext(Tbl tbl) {
		return new TableContext(tbl, this);
	}

	/**
	 * The table context of one paragraph, found through its parent pointers: the nearest
	 * enclosing cell, its row and its table, through whatever lies between ({@code w:sdt},
	 * {@code w:customXml}, {@code w:smartTag}).  Null where the paragraph is in no table, where
	 * a story begins before a cell is reached (a text box, a footnote, endnote or comment, a
	 * header, a footer, the body), or where the pointers are not there: content created with
	 * the ObjectFactory and added with {@code getContent().add()} has none, while unmarshalled,
	 * cloned and deep-copied content has them.
	 *
	 * <p>Each call builds a {@link TableContext}, a walk of the table's rows.  That is right
	 * for "what formatting does this paragraph have"; code resolving every paragraph of a
	 * document walks it with a {@link org.docx4j.model.table.TableContextTracker} instead, since
	 * calling this for each paragraph of a large table is quadratic.</p>
	 * @since 17.3.1
	 */
	public CellContext cellContextOf(P p) {
		Tc tc = null;
		Tr tr = null;
		for (Object o = parentOf(p); o != null; o = parentOf(o)) {
			if (o instanceof org.docx4j.wml.CTTxbxContent || o instanceof org.docx4j.wml.CTFtnEdn
					|| o instanceof org.docx4j.wml.Comments.Comment || o instanceof org.docx4j.wml.Hdr
					|| o instanceof org.docx4j.wml.Ftr || o instanceof org.docx4j.wml.Body
					|| o instanceof org.docx4j.wml.Document) {
				return null;
			}
			if (o instanceof Tc) {
				if (tc == null) tc = (Tc) o;
			} else if (o instanceof Tr) {
				if (tc != null && tr == null) tr = (Tr) o;
			} else if (o instanceof Tbl) {
				return tr == null ? null : tableContext((Tbl) o).forParagraph(tr, tc, p.getPPr());
			}
		}
		return null;
	}

	private static Object parentOf(Object o) {
		return (o instanceof org.jvnet.jaxb.lang.Child) ? ((org.jvnet.jaxb.lang.Child) o).getParent() : null;
	}

	/**
	 * The paragraph properties which apply to a paragraph in a table cell: as
	 * {@link #getEffectivePPr(PPr)}, with the table style's contribution (its own w:pPr, then
	 * the conditional formats the paragraph is under) between the document defaults and the
	 * paragraph's style, and [MS-DOCX]'s justification exception where it applies.
	 *
	 * @param cellContext where the paragraph sits; null for a paragraph in no table, which
	 *        resolves exactly as {@link #getEffectivePPr(PPr)}
	 * @return a live object where the paragraph has no direct formatting; clone it before changing it
	 * @since 17.3.1
	 */
	public PPr getEffectivePPr(PPr expressPPr, CellContext cellContext) throws CyclicStylesException {
		if (!composes(cellContext)) {
			return getEffectivePPr(expressPPr);
		}
		PPr composed = composedPPr(sourceParagraphStyleOf(expressPPr), cellContext);
		if (hasDirectPPrFormatting(expressPPr)) {
			PPr effectivePPr = (PPr)XmlUtils.deepCopy(composed);
			applyPPr(expressPPr, effectivePPr);
			return effectivePPr;
		}
		return composed;
	}

	/**
	 * The run properties which apply to a run in a table cell: as
	 * {@link #getEffectiveRPr(RPr, PPr)}, with the table style's run properties (its own,
	 * then its conditional formats') as a level of the style hierarchy beneath the paragraph
	 * style's (the toggle properties combine across the two, ECMA-376-1 &#xa7;17.7.3), and
	 * [MS-DOCX]'s size exception where it applies.
	 *
	 * @param cellContext where the paragraph sits; null resolves exactly as
	 *        {@link #getEffectiveRPr(RPr, PPr)}
	 * @return a new object each call
	 * @since 17.3.1
	 */
	public RPr getEffectiveRPr(RPr expressRPr, PPr pPr, CellContext cellContext) throws CyclicStylesException {
		if (!composes(cellContext)) {
			return getEffectiveRPr(expressRPr, pPr);
		}
		RPr effectiveRPr = (RPr)XmlUtils.deepCopy(composedRPr(sourceParagraphStyleOf(pPr), cellContext));
		applyCharacterStyleAndDirect(expressRPr, effectiveRPr);
		return effectiveRPr;
	}

	/**
	 * The run properties of the mark of a paragraph in a table cell: as
	 * {@link #getEffectiveParagraphMarkRPr(PPr)}, with the table level beneath the paragraph
	 * style's.
	 * @since 17.3.1
	 */
	public RPr getEffectiveParagraphMarkRPr(PPr pPr, CellContext cellContext) throws CyclicStylesException {
		if (!composes(cellContext)) {
			return getEffectiveParagraphMarkRPr(pPr);
		}
		RPr effectiveRPr = (RPr)XmlUtils.deepCopy(composedRPr(sourceParagraphStyleOf(pPr), cellContext));
		if (pPr!=null && pPr.getRPr()!=null) {
			applyMarkRPr(pPr.getRPr(), effectiveRPr);
		}
		return effectiveRPr;
	}

	/** Whether a paragraph in this context is composed over its table level: where the table
	 *  style gives it text formatting, or, under [MS-DOCX]'s size exception, where the style
	 *  formats text anywhere ({@link CellContext#styleFormatsText()}).  @since 17.3.1 */
	private boolean composes(CellContext cellContext) {
		return cellContext != null && (cellContext.formatsText()
				|| (tableStyleSizeJcException && cellContext.styleFormatsText()));
	}

	/** The paragraph's style for composing over a table level: where it names a synthetic
	 *  style (the preprocess has run), the style that stands for, so the table level is not
	 *  applied twice.  @since 17.3.1 */
	private String sourceParagraphStyleOf(PPr pPr) {
		return existingParagraphStyle(sourceStyleOf(paragraphStyleOf(pPr)));
	}

	/** The table level's w:pPr: the style's own, then its conditional formats'; null if none. */
	private static PPr tableLevelPPr(CellContext ctx) {
		PPr out = ctx.getTableStyle().getPPr() == null ? null : StyleUtil.apply(ctx.getTableStyle().getPPr(), (PPr)null);
		for (CTTblStylePr pr : ctx.getTextConditions()) {
			out = StyleUtil.apply(pr.getPPr(), out);
		}
		return out;
	}

	/** The table level's w:rPr: the style's own, then its conditional formats'; null if none. */
	private static RPr tableLevelRPr(CellContext ctx) {
		RPr out = ctx.getTableStyle().getRPr() == null ? null : StyleUtil.apply(ctx.getTableStyle().getRPr(), (RPr)null);
		for (CTTblStylePr pr : ctx.getTextConditions()) {
			out = StyleUtil.apply(pr.getRPr(), out);
		}
		return out;
	}

	/*
	 * The composition is ParagraphStylesInTableFix's (17.2.0) moved, not reinvented: document
	 * defaults, the table level over them, the paragraph style's chain over that (for the run
	 * properties a level of its own, the toggles combined), then the [MS-DOCX] exception.  The
	 * preprocess built it into a synthetic paragraph style per (paragraph style, table style,
	 * conditions); this is the same thing, cached per (paragraph style, table level).
	 */
	private PPr composedPPr(String styleId, CellContext ctx) throws CyclicStylesException {
		Composition key = new Composition(styleId, ctx.getKey());
		PPr composed = composedPPr.get(key);
		if (composed != null) return composed;

		PPr tableLevel = tableLevelPPr(ctx);
		composed = (PPr)XmlUtils.deepCopy(documentDefaultPPr);
		if (tableLevel != null) {
			StyleUtil.apply(tableLevel, composed);
		}
		applyPPr(chainPPr(styleId), composed);
		if (tableStyleSizeJcException && tableLevel != null && tableLevel.getJc() != null
				&& paragraphStyleGivesWay(styleId, false)) {
			composed.setJc(XmlUtils.deepCopy(tableLevel.getJc()));
		}
		composedPPr.put(key, composed);
		return composed;
	}

	private RPr composedRPr(String styleId, CellContext ctx) throws CyclicStylesException {
		Composition key = new Composition(styleId, ctx.getKey());
		RPr composed = composedRPr.get(key);
		if (composed != null) return composed;

		RPr tableOnly = tableLevelRPr(ctx);
		RPr tableLevel = (RPr)XmlUtils.deepCopy(documentDefaultRPr);
		if (tableOnly != null) {
			StyleUtil.apply(tableOnly, tableLevel);
		}
		RPr paragraphLevel = chainRPr(styleId);
		composed = (RPr)XmlUtils.deepCopy(tableLevel);
		applyRPr(paragraphLevel, composed);
		// the table and the paragraph style are two levels of the hierarchy: the twelve
		// toggles combine across them rather than the paragraph's overriding (17.7.3)
		StyleUtil.applyToggles(paragraphLevel, tableLevel, documentDefaultRPr, composed);
		/* The size the table level gives is its own where the table style states one, else
		 * the document defaults' where they state one (17.3.1): Word applies the exception
		 * wherever the table style formats text at all, not only where it states a size -
		 * measured on the table-style-size-trigger probes (CR-001 batch 53, corpus document
		 * 1912): in mode 12, with docDefaults 11pt and Normal 12pt, a table style with only a
		 * w:pPr (TableGrid's usual spacing), only an rPr colour, or only a firstRow format sets
		 * its table's paragraphs at 11pt; with none of these, at Normal's 12pt.  But where
		 * neither the table style nor the docDefaults state a size, Normal keeps its 12pt, not
		 * the 10pt Word falls back to: corpus documents 10244 (a TableGrid table of ListParagraph
		 * paragraphs) and 12723 (a Medium Shading 1 table of Normal ones) have no docDefaults
		 * size, and Word draws those tables at 12pt (gate b148), as 6115, whose docDefaults
		 * say 11pt, has its TableGrid table at 11pt. */
		boolean tableStatesSize = tableOnly != null && tableOnly.getSz() != null;
		if (tableStyleSizeJcException && ctx.styleFormatsText() && tableLevel.getSz() != null
				&& (tableStatesSize || docDefaultsStateSize)
				&& paragraphStyleGivesWay(styleId, true)) {
			composed.setSz(XmlUtils.deepCopy(tableLevel.getSz()));
		}
		composedRPr.put(key, composed);
		return composed;
	}

	/**
	 * [MS-DOCX]'s exception, for a paragraph in a table whose style formats text (for the
	 * size; since 17.3.1 the style need not state one) or states a justification: the
	 * paragraph's style gives way to it if the style is the default
	 * paragraph style, or states no size (justification) of its own, and resolves to 12pt
	 * (left).  A style of the paragraph's own which states one keeps it.  As
	 * ParagraphStylesInTableFix applied it (measured there with Word 2010; CR-030 T6 with Word
	 * 365 in modes 12 and 14).
	 */
	private boolean paragraphStyleGivesWay(String styleId, boolean size) throws CyclicStylesException {
		boolean isDefault = styleId == null || styleId.equals(defaultParagraphStyleId);
		Style express = getLiveStyle(styleId);
		if (!isDefault && express != null) {
			if (size && express.getRPr() != null && express.getRPr().getSz() != null) return false;
			if (!size && express.getPPr() != null && express.getPPr().getJc() != null) return false;
		}
		if (size) {
			// no style at all (no w:pStyle, and the package has no default paragraph style): the document
			// defaults are what the paragraph resolves to.  getEffectiveRPr(String) has no answer for a null id,
			// and until 17.3.9 threw NullPointerException here (from logMissing), which lost the paragraph: every
			// such paragraph in a table whose style formats text, in a package below mode 15 whose document
			// defaults state a size - which, since CR-085, Word's defaults do where w:rPrDefault is absent
			RPr effective = styleId == null ? documentDefaultRPr : getEffectiveRPr(styleId);
			return effective != null && effective.getSz() != null && effective.getSz().getVal() != null
					&& effective.getSz().getVal().intValue() == 24;
		} else {
			PPr effective = getEffectivePPr(styleId);
			return effective != null && effective.getJc() != null
					&& effective.getJc().getVal() == JcEnumeration.LEFT;
		}
	}

	// ---------------------------------------------------------------- the chains

	/**
	 * The id of the paragraph style a paragraph's {@code w:pStyle} of this value gives it: the id itself where it
	 * names a paragraph style; the default paragraph style's where it is null or empty, names no style, or names a
	 * style which is not a paragraph style - a character style (even one linked to a paragraph style), a table
	 * style - as Word reads it (measured: each drawn as Normal, round style-fallbacks, wps01 to wps05; CR-085 phase
	 * 1b.  Until 17.3.9 a character style's run properties were applied, and a table style stood in for Normal).
	 * A style with no {@code w:type} is a paragraph style.  A synthetic id ({@link #styleIdFor}) is kept.
	 *
	 * @return the id; null where the default applies and the package has no default paragraph style
	 * @since 17.3.9
	 */
	public String paragraphStyleIdFor(String pStyleVal) {
		if (pStyleVal == null || pStyleVal.isEmpty()) return defaultParagraphStyleId;
		return existingParagraphStyle(pStyleVal);
	}

	/** The paragraph's style: its w:pStyle where that names a paragraph style that exists, else the default paragraph style. */
	private String paragraphStyleOf(PPr pPr) {
		if (pPr == null || pPr.getPStyle() == null) {
			return defaultParagraphStyleId;
		}
		String styleId = pPr.getPStyle().getVal();
		if (styleId == null) {
			if (log.isWarnEnabled()) {
				log.warn("Missing style id: " + XmlUtils.marshaltoString(pPr));
			}
			return defaultParagraphStyleId;
		}
		return existingParagraphStyle(styleId);
	}

	/** styleId if it names a paragraph style that exists, else the default paragraph style's id (logged): see
	 *  {@link #paragraphStyleIdFor(String)}. */
	private String existingParagraphStyle(String styleId) {
		if (styleId == null) return defaultParagraphStyleId;
		Style style = getLiveStyle(styleId);
		if (style == null) {
			logMissing(styleId);
			return defaultParagraphStyleId;
		}
		if (style.getType() != null && !"paragraph".equals(style.getType())) {
			if (notParagraphStyleLogged.add(styleId)) {
				log.warn("w:pStyle " + styleId + " names a " + style.getType() + " style; read as the default paragraph style, as Word reads it (logged once)");
			}
			return defaultParagraphStyleId;
		}
		return styleId;
	}

	private final java.util.Set<String> notParagraphStyleLogged = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/**
	 * A paragraph style's w:basedOn chain merged root-first, WITHOUT the document
	 * defaults: what the style contributes on its own.  An empty pPr for null or a
	 * missing style.  A live, cached object: clone before changing.
	 * @since 17.2.0
	 */
	public PPr getChainPPr(String styleId) throws CyclicStylesException {
		return chainPPr(styleId);
	}

	/**
	 * A style's w:basedOn chain merged root-first, WITHOUT the document defaults: for a
	 * character style, what it contributes over the paragraph's run properties.  An empty
	 * rPr for null or a missing style.  A live, cached object: clone before changing.
	 * @since 17.2.0
	 */
	public RPr getChainRPr(String styleId) throws CyclicStylesException {
		return chainRPr(styleId);
	}

	/** A style's w:basedOn chain merged root-first, without the document defaults; cached.  An empty pPr for null or a missing style. */
	private PPr chainPPr(String styleId) throws CyclicStylesException {
		if (styleId == null) return factory.createPPr();
		PPr chain = chainPPr.get(styleId);
		if (chain != null) return chain;
		chain = factory.createPPr();
		for (Style style : ancestry(styleId)) {
			applyPPr(headingLayer(style), chain);
		}
		chainPPr.put(styleId, chain);
		return chain;
	}

	/**
	 * A character style's chain as a level over a run or a paragraph mark: chainRPr without its highlight, since
	 * Word draws no highlight from a character style (CR-060 section 13, round 6: alone, with bold, or through
	 * w:basedOn; its save writes w:highlight="none" on such a run).  A paragraph style's highlight and a run's own
	 * are drawn.  Cached; live: clone before changing.
	 */
	private RPr characterLevel(String styleId) throws CyclicStylesException {
		RPr chain = chainRPr(styleId);
		if (chain.getHighlight() == null) return chain;
		RPr level = characterLevelRPr.get(styleId);
		if (level != null) return level;
		level = (RPr) XmlUtils.deepCopy(chain);
		level.setHighlight(null);
		characterLevelRPr.put(styleId, level);
		return level;
	}

	/** A style's w:basedOn chain merged root-first, without the document defaults; cached.  An empty rPr for null or a missing style. */
	private RPr chainRPr(String styleId) throws CyclicStylesException {
		if (styleId == null) return factory.createRPr();
		RPr chain = chainRPr.get(styleId);
		if (chain != null) return chain;
		chain = factory.createRPr();
		for (Style style : ancestry(styleId)) {
			applyRPr(style.getRPr(), chain);
		}
		chainRPr.put(styleId, chain);
		return chain;
	}
	
	org.docx4j.wml.ObjectFactory factory = new org.docx4j.wml.ObjectFactory();
	
	/**
	 * Whether the paragraph states any formatting of its own: {@link StyleUtil#hasDirectFormatting(org.docx4j.wml.PPrBase)}
	 * over every member of {@link org.docx4j.model.styles.PropertyCatalogue#PARAGRAPH}.
	 * Any rPr is intentionally ignored, since pPr/rPr is not applicable to anything
	 * except the paragraph mark.  (Until 17.2.0 this was a hand-kept list of 17 of the
	 * 34 members, to which each fidelity batch added one more: w:framePr, w:contextualSpacing,
	 * w:suppressAutoHyphens; a paragraph whose only direct formatting was w:mirrorIndents
	 * or w:textDirection resolved as having none.)
	 */
	private boolean hasDirectPPrFormatting(PPr pPrToApply) {
		return StyleUtil.hasDirectFormatting(pPrToApply);
	}
	
	

	protected void applyPPr(PPr pPrToApply, PPr effectivePPr) {
        if(log.isDebugEnabled()) {
            log.debug("apply " + XmlUtils.marshaltoString(pPrToApply, true, true)
                    + "\n\r to " + XmlUtils.marshaltoString(effectivePPr, true, true));
        }
		StyleUtil.apply(pPrToApply, effectivePPr, this.numberingDefinitionsPart);
        if(log.isDebugEnabled()) {
            log.debug("result " + XmlUtils.marshaltoString(effectivePPr, true, true));
        }
	}
	
	protected void applyRPr(RPr rPrToApply, RPr effectiveRPr) {
		if (rPrToApply==null) {
			return;
		}
		StyleUtil.apply(rPrToApply, effectiveRPr);
	}	
	
	protected void applyRPr(ParaRPr rPrToApply, RPr effectiveRPr) {
		if (rPrToApply==null) {
			return;
		}
		StyleUtil.apply(rPrToApply, effectiveRPr);
	}	
	
	/**
	 * Whether the run states any formatting of its own: {@link StyleUtil#hasDirectFormatting(RPr)}
	 * over every member of {@link org.docx4j.model.styles.PropertyCatalogue#RUN} but the
	 * style reference.  (Until 17.2.0 this was a hand-kept list of 19 of the 40 members -
	 * "taken directly from RPr, and so is comprehensive", it said - so a run whose only
	 * direct formatting was w:rtl, w:position, w:szCs, w:w, w:kern or w:cs resolved as
	 * having none.)
	 * @deprecated since 17.2.0: {@link StyleUtil#hasDirectFormatting(RPr)}
	 */
	@Deprecated
	public boolean hasDirectRPrFormatting(RPr rPrToApply) {
		return StyleUtil.hasDirectFormatting(rPrToApply);
	}
	
	private boolean hasDirectRPrFormatting(ParaRPr rPrToApply) {
		return StyleUtil.hasDirectFormatting(rPrToApply);
	}
	
    private static final String HEADING_STYLE = "Heading";

    private static final java.util.regex.Pattern HEADING_NAME = java.util.regex.Pattern.compile("heading ([1-9])", java.util.regex.Pattern.CASE_INSENSITIVE);

    /**
     * The outline level (1-9) of a built-in heading style, from its w:name ("heading 1"
     * ... "heading 9"), or -1.  Word identifies built-in styles by name, so this holds in
     * every locale; {@link #getLvlFromHeadingStyle(String)} keys on the English styleId.
     * @since 17.2.0
     */
    public static int headingLevelByName(Style style) {
    	if (style == null || style.getName() == null || style.getName().getVal() == null) return -1;
    	java.util.regex.Matcher m = HEADING_NAME.matcher(style.getName().getVal().trim());
    	return m.matches() ? Integer.parseInt(m.group(1)) : -1;
    }
	
    /*
     * @since 3.0.2
     */
    public int getLvlFromHeadingStyle(String style){
    	// Note that this is done using the style ID, not its OutlineLevel,
    	// since Word does it purely on the name of the style!
        int level = -1;
        try{
            level = Integer.parseInt(style.substring(HEADING_STYLE.length(), style.length()).trim());
        } catch (NumberFormatException ex){
            //log.debug(style + " - what level is this? ");
        }

        return level;
    }	
	
	/**
	 * A style's own w:pPr as a layer of its chain.  The built-in heading styles have a
	 * fixed outline level, which Word takes from the style's built-in NAME ("heading 1"
	 * ... "heading 9", the same in every locale; the styleId is localised:
	 * "berschrift1", "Titre1"), whatever w:outlineLvl the style declares: where they
	 * differ the layer is a copy with the level from the name, and the styles part is not
	 * touched (until 17.2.0 this keyed on the id prefix "Heading" and wrote the level into
	 * the style).
	 */
	private PPr headingLayer(Style style) {
		PPr layer = style.getPPr();
		int headingLevel = headingLevelByName(style);
		if (headingLevel > 0 && layer != null
				&& layer.getOutlineLvl() != null && layer.getOutlineLvl().getVal() != null
				&& layer.getOutlineLvl().getVal().intValue() != headingLevel - 1) {
			log.debug(style.getStyleId() + " - outline level " + (headingLevel - 1) + " from its name, not the declared " + layer.getOutlineLvl().getVal());
			layer = XmlUtils.deepCopy(layer);
			layer.getOutlineLvl().setVal(BigInteger.valueOf(headingLevel - 1));
		}
		return layer;
	}

    private void initialiseLiveStyles() {

    	log.debug("initialiseLiveStyles()");
    	synchronized (styles.getStyle()) { // the lock a caller adding a style while others resolve holds
    		liveStyles.clear();
    		scanStyles();
    	}
    }

    /** (Re)read the styles part into liveStyles.  A style with no id is skipped (it can be
     *  neither referenced nor keyed).  Called holding the styles list's monitor (Threads, above). */
    private void scanStyles() {
		java.util.List<org.docx4j.wml.Style> list = styles.getStyle();
		boolean tableStyle = false;
		for ( org.docx4j.wml.Style s : list ) {
			if ("table".equals(s.getType()) && isBuiltInNormalTable(s)) tableStyle = true;
			if (s.getStyleId() == null) continue;
			if (liveStyles.put(s.getStyleId(), s) == null) {
				log.debug("live style: " + s.getStyleId() );
			}
		}
		builtInNormalTableSeen = tableStyle;
		scannedStyleCount = list.size();
		// an added style can give a style a base it lacked, or a default: the effective bases are worked out again
		basedOnChains.clear();
		stylePositions = null;

    }

    /**
     * Get the style with this styleId, looking first in the liveStyles map, and where it
     * is missing there, rescanning the styles part.  The map is built when this
     * PropertyResolver is constructed, and the PropertyResolver is then cached on the
     * MainDocumentPart for the life of the package (see
     * MainDocumentPart.getPropertyResolver), so without the rescan a style added to the
     * styles part afterwards would be invisible to style resolution.  The rescan is on
     * the miss path only, and only when the styles list's size has changed since it was
     * last scanned (since 17.2.0; a style which is genuinely absent used to cost one pass
     * over the styles list per lookup).
     *
     * Note that this handles styles *added* since construction, not styles modified or
     * removed: resolved properties are cached (the chain and effective maps), so a
     * change to an existing style's definition is not picked up.  For that, see
     * {@link #refresh()}.
     *
     * @since 17.0.4
     */
    private Style getLiveStyle(String styleId) {

    	if (styleId==null) return null;

    	Style result = liveStyles.get(styleId);
    	if (result==null) {
    		// styles is the styles part's own JAXB element (not a copy), so this picks up styles
    		// added since the map was built.  Under the list's monitor, which a caller adding a style
    		// while others resolve holds too (see Threads, above): until 17.3.8 the list was read with
    		// no lock, and a scan racing an add could count the added style without having seen it,
    		// so that it was never found
    		java.util.List<org.docx4j.wml.Style> list = styles.getStyle();
    		synchronized (list) {
    			if (list.size() != scannedStyleCount) {
    				scanStyles();
    			}
    		}
    		result = liveStyles.get(styleId);
    	}
    	return result;
    }

    /**
     * Discard cached state and re-read the styles part.  A style merely <em>added</em>
     * to the styles part since this PropertyResolver was constructed is picked up
     * automatically, but resolved style properties are cached, so if you have
     * <em>modified</em> or <em>removed</em> a style (or replaced the styles part's
     * JAXB element), call this to make the change visible.  The theme colours are
     * re-read too (a changed theme part or {@code w:clrSchemeMapping}, since 17.3.3).
     *
     * @since 17.0.4
     */
    public void refresh() throws Docx4JException {

    	chainPPr.clear();
    	chainRPr.clear();
    	characterLevelRPr.clear();
    	effectivePPrByStyle.clear();
    	effectiveRPrByStyle.clear();
    	tableStyleChains.clear();
    	composedPPr.clear();
    	composedRPr.clear();
    	themeColors = null;
    	init();
    }

	
    /**
     * Activate a style contained in docx4j's KnownStyles.xml, making it available for use in the document.
     * This is a recursive process, since if the style is based on another style, that other style must also be activated.
     *
     * <p>Activating a style is an edit, and the style goes into the package.  Where the package has no styles part
     * (this resolver being the one {@code MainDocumentPart.getPropertyResolver()} gives for it since 17.3.9, over
     * docx4j's default styles held apart, CR-085), docx4j's default styles part is added to the package first, as
     * {@code getPropertyResolver()} itself added it until 17.3.9, and the style is activated through the package's
     * resolver, which from then on is a different one, over that part: ask
     * {@code MainDocumentPart.getPropertyResolver()} again rather than keep this one.</p>
     *
     * <p>Where the document has the style under another id, as one written by Word in another language does, the
     * document's own definition is what is made available under this id.  To use the document's id instead, see
     * {@link #activateStyleForId(String)}.  What an added style is based on is the document's own style too.  Until
     * 17.3.10 docx4j's were added beside them, and Word took docx4j's Normal for the whole document.</p>
     *
     * @param styleId
     * @return
     */
    public boolean activateStyle( String styleId  ) {

    	PropertyResolver packages = packagesResolverForAnEdit();
    	if (packages != null) return packages.activateStyle(styleId);
    	return activateKnownStyle(styleId);
    }

    /**
     * For an edit through a resolver over docx4j's default styles held apart: the package's styles part, added
     * (docx4j's default one, as {@code getStyleDefinitionsPart(true)} adds it), and the package's resolver over it.
     * Null where this resolver is over the package's own styles part already (the usual case), and where the part
     * couldn't be added, in which case the edit is made here and logged.  No lock is held on the way in, and the
     * resolver returned is not one over styles held apart, so the delegation is one step deep.
     */
    private PropertyResolver packagesResolverForAnEdit() {
    	if (!stylesHeldApart) return null;
    	try {
    		MainDocumentPart main = wordMLPackage.getMainDocumentPart();
    		if (main.getStyleDefinitionsPart(true) != null) {
    			PropertyResolver packages = main.getPropertyResolver();
    			if (packages != null && packages != this && !packages.stylesHeldApart) {
    				log.debug("An edit through a resolver over styles held apart: the package now has a styles part, and its resolver takes the edit");
    				return packages;
    			}
    		}
    	} catch (Docx4JException e) {
    		log.error(e.getMessage(), e);
    	}
    	log.warn("The package has no styles part and none could be added: the style is activated in styles held apart, and won't be saved");
    	return null;
    }

    /**
     * As {@link #activateStyle(String)}, and says which id the style has in this document, for the caller to use: a
     * document written by Word in another language has the built-in styles under other ids (in German, heading 2 is
     * {@code berschrift2}).  The document's own style is used where it has one; nothing is added for it.
     *
     * @param styleId the id the style has in KnownStyles.xml, such as Heading2, or that of a style in the document
     * @return the id to refer to the style by, or null where there is no such style
     * @since 17.3.10
     */
    public String activateStyleForId(String styleId) {

    	PropertyResolver packages = packagesResolverForAnEdit();
    	if (packages != null) return packages.activateStyleForId(styleId);
    	if (getLiveStyle(styleId)!=null) return styleId;
    	return knownStyleInDocument(styleId);
    }

    /** {@link #activateStyle(String)} in the styles this resolver is over. */
    private boolean activateKnownStyle( String styleId  ) {

    	if (getLiveStyle(styleId)!=null) {
    		// Its already live - nothing to do
    		return true;
    	}
    	Style known = StyleDefinitionsPart.getKnownStyles().get(styleId); // NB KnownStyles.xml, not those in docx!
    	Style documents = known==null ? null : documentsOwn(known);
    	if (documents!=null) {
    		// The document has this built-in under another id, but the caller will use the one asked for.  So it gets
    		// the document's own definition under that id too: Word reads two styles of one built-in name as one, taking
    		// the last definition for both, so docx4j's here would restyle what the document has (round styleids-w1)
    		Style copy = XmlUtils.deepCopy(documents);
    		copy.setStyleId(styleId);
    		// a default style may be based on this very id, which the document lacks (pandoc's Table, on TableNormal)
    		if (copy.getBasedOn()!=null && styleId.equals(copy.getBasedOn().getVal())) copy.setBasedOn(null);
    		addStyle(copy, null);
    		return true;
    	}
    	return knownStyleInDocument(styleId)!=null;
    }

    /**
     * The id under which the document has this known style: its own, where it has one, else that of a copy of the
     * known style, added now with what it is based on and linked to.  Null where there is no such known style.
     */
    private String knownStyleInDocument(String knownId) {

    	Style known = StyleDefinitionsPart.getKnownStyles().get(knownId);
    	if (known==null) {
    		if (getLiveStyle(knownId)!=null) return knownId;
    		log.error("Unknown style: " + knownId);
    		return null;
    	}
    	Style documents = documentsOwn(known);
    	if (documents!=null) return documents.getStyleId();

    	// A copy: the known style is docx4j's, shared by every document (until 17.3.10 it was added itself, so an
    	// edit to it in one document changed it for every document that activated it later; CR-103)
    	Style s = XmlUtils.deepCopy(known);
    	// the id may be a style of another name's; Word then uses the id with a 1 after it
    	String id = knownId;
    	for (int i = 1; getLiveStyle(id)!=null; i++) id = knownId + i;
    	s.setStyleId(id);
    	addKnownList(s);
    	addStyle(s, null);

    	// what it is based on and linked to, by the ids they have here (added first, so that a style and its linked
    	// one, which name each other, end)
    	if (!standsWithoutNormalTable(s) && s.getBasedOn()!=null) {
    		String basedOn = knownStyleInDocument(s.getBasedOn().getVal()); // KnownStyles.xml has no cycles
    		if (basedOn!=null) s.getBasedOn().setVal(basedOn);
    	}
    	if (s.getLink()!=null) {
    		String link = knownStyleInDocument(s.getLink().getVal());
    		if (link!=null) {
    			s.getLink().setVal(link);
    			Style linked = getLiveStyle(link);
    			if (linked!=null && linked.getLink()!=null && knownId.equals(linked.getLink().getVal())) linked.getLink().setVal(id);
    		}
    	}
    	if (s.getNext()!=null) {
    		Style next = StyleDefinitionsPart.getKnownStyles().get(s.getNext().getVal());
    		next = next==null ? null : documentsOwn(next);
    		if (next!=null) s.getNext().setVal(next.getStyleId());
    	}
    	return id;
    }

    /**
     * A table style based on Normal Table, added to a document which has none, is based on nothing, and has Normal
     * Table's indent and cell margins as its own where it states none.  With Normal Table added too, Word gives its
     * cell margins of 108 twips to every table in the document which names no style, where they had been 10; and with
     * neither, the style's own tables have none (docx4j-python's round cr047-c, grid and grid365).
     *
     * @return whether the style was one of those
     */
    private boolean standsWithoutNormalTable(Style s) {

    	if (!"table".equals(type(s)) || s.getBasedOn()==null) return false;
    	Style normalTable = StyleDefinitionsPart.getKnownStyles().get(s.getBasedOn().getVal());
    	if (normalTable==null || !isBuiltInNormalTable(normalTable) || normalTable.getTblPr()==null
    			|| documentsOwn(normalTable)!=null) return false;
    	s.setBasedOn(null);
    	if (s.getTblPr()==null) s.setTblPr(Context.getWmlObjectFactory().createCTTblPrBase());
    	CTTblPrBase from = normalTable.getTblPr(), to = s.getTblPr();
    	if (to.getTblInd()==null) to.setTblInd(XmlUtils.deepCopy(from.getTblInd()));
    	if (to.getTblCellMar()==null) to.setTblCellMar(XmlUtils.deepCopy(from.getTblCellMar()));
    	return true;
    }

    /**
     * The document's own style for a known one, or null: the style of its type and {@code w:name}, whatever its id
     * (Word reads a built-in by its name, in any case), which isn't {@code w:customStyle="1"} unless the known one
     * is.  Measured: rounds styleids-w1, normal-default, style-fallbacks.  A name's aliases after a comma ("heading
     * 2,h2") are left aside, which is docx4j's choice, so as not to add a second heading 2: Word names that style
     * heading 2 when it saves, but as a custom style, with no outline level.
     * Also a style with the known one's id and no name; for a known default style, the document's own default of that
     * type; and for the character style linked to a heading, say, the one the document's heading is linked to, whose
     * name is in the document's language.
     */
    private Style documentsOwn(Style known) {

    	String name = builtInName(known);
    	Style sameId = getLiveStyle(known.getStyleId());
    	if (sameId!=null && type(known).equals(type(sameId))
    			&& (sameId.getName()==null || name.equalsIgnoreCase(builtInName(sameId)))) return sameId;

    	// the last of them, since that is the definition Word uses; one with aliases only where there is no other
    	Style byName = null, withAliases = null, byDefault = null;
    	synchronized (styles.getStyle()) { // the lock a scan takes (getLiveStyle)
    		for (Style s : styles.getStyle()) {
    			if (s==null || s.getStyleId()==null || !type(known).equals(type(s))) continue;
    			if (name.equalsIgnoreCase(builtInName(s)) && (known.isCustomStyle() || !s.isCustomStyle())) {
    				if (s.getName().getVal().indexOf(',') < 0) byName = s;
    				else withAliases = s;
    			}
    			if (known.isDefault() && s.isDefault()) byDefault = s;
    		}
    	}
    	if (byName!=null) return byName;
    	if (withAliases!=null) return withAliases;
    	if (byDefault!=null) return byDefault;

    	if ("character".equals(type(known)) && known.getLink()!=null) {
    		Style knownParagraph = StyleDefinitionsPart.getKnownStyles().get(known.getLink().getVal());
    		Style paragraph = knownParagraph==null || "character".equals(type(knownParagraph)) ? null : documentsOwn(knownParagraph);
    		if (paragraph!=null && paragraph.getLink()!=null) return getLiveStyle(paragraph.getLink().getVal());
    	}
    	return null;
    }

    /**
     * Whether two style ids are one style to Word: the same id, or two styles of one type and {@code w:name}, neither
     * custom, which Word merges (round styleids-w1).  {@link #activateStyle(String)} makes such a pair where the
     * document has the style under another id.
     *
     * @since 17.3.10
     */
    public boolean isSameStyle(String id1, String id2) {
    	if (id1==null || id2==null) return false;
    	if (id1.equals(id2)) return true;
    	Style a = getLiveStyle(id1), b = getLiveStyle(id2);
    	if (a==null || b==null || a.isCustomStyle() || b.isCustomStyle() || !type(a).equals(type(b))) return false;
    	return a.getName()!=null && b.getName()!=null && a.getName().getVal()!=null
    			&& a.getName().getVal().equalsIgnoreCase(b.getName().getVal());
    }

    private static String type(Style s) {
    	return s.getType()==null ? "paragraph" : s.getType();
    }

    /** The style's w:name without any aliases after a comma; empty where it has none. */
    private static String builtInName(Style s) {
    	String name = s.getName()==null || s.getName().getVal()==null ? "" : s.getName().getVal();
    	int comma = name.indexOf(',');
    	return (comma < 0 ? name : name.substring(0, comma)).trim();
    }

    /**
     * A known list style (List Bullet 1-5, List Number 1-5, the list styles 1 / 1.1 / 1.1.1, 1 / a / i and
     * Article / Section) brings its list, as Word adds it when such a style is first used: a copy of its list
     * definition from {@link StyleDefinitionsPart#getKnownNumbering()}, added to the package's numbering part (which is
     * added if the package has none) at the next free abstractNumId and numId, and the style's numPr given that numId.
     * Nothing where there is no KnownNumbering.xml beside KnownStyles.xml (docx4j-17.3.9/'s styles), as until 17.3.10.
     * CR-103.
     */
    private void addKnownList(org.docx4j.wml.Style s) {

    	if (s.getPPr()==null || s.getPPr().getNumPr()==null || s.getPPr().getNumPr().getNumId()==null
    			|| s.getPPr().getNumPr().getNumId().getVal()==null) {
    		return;
    	}
    	org.docx4j.wml.Numbering known = StyleDefinitionsPart.getKnownNumbering();
    	if (known==null || wordMLPackage==null || wordMLPackage.getMainDocumentPart()==null) {
    		return;
    	}
    	BigInteger knownNumId = s.getPPr().getNumPr().getNumId().getVal();
    	org.docx4j.wml.Numbering.Num num = null;
    	for (org.docx4j.wml.Numbering.Num n : known.getNum()) {
    		if (knownNumId.equals(n.getNumId())) num = n;
    	}
    	org.docx4j.wml.Numbering.AbstractNum abstractNum = null;
    	if (num!=null && num.getAbstractNumId()!=null) {
    		for (org.docx4j.wml.Numbering.AbstractNum a : known.getAbstractNum()) {
    			if (num.getAbstractNumId().getVal().equals(a.getAbstractNumId())) abstractNum = a;
    		}
    	}
    	if (abstractNum==null) {
    		log.warn("Known style " + s.getStyleId() + " names list " + knownNumId + ", which KnownNumbering.xml doesn't define; its numId is left as it is");
    		return;
    	}
    	try {
    		MainDocumentPart main = wordMLPackage.getMainDocumentPart();
    		NumberingDefinitionsPart ndp = main.getNumberingDefinitionsPart();
    		if (ndp==null) {
    			ndp = new NumberingDefinitionsPart();
    			ndp.setJaxbElement(Context.getWmlObjectFactory().createNumbering());
    			main.addTargetPart(ndp);
    		}
    		org.docx4j.wml.Numbering.Num added = ndp.addAbstractListNumberingDefinition(XmlUtils.deepCopy(abstractNum));
    		s.getPPr().getNumPr().getNumId().setVal(added.getNumId());
    		numberingDefinitionsPart = ndp;
    	} catch (org.docx4j.openpackaging.exceptions.InvalidFormatException e) {
    		log.error("Known style " + s.getStyleId() + ": its list couldn't be added: " + e.getMessage(), e);
    	}
    }

    /**
     * Add this style to the package's styles (replacing one of its id), with what it is based on and linked to.
     * An edit: where the package has no styles part, one is added first, as {@link #activateStyle(String)} says.
     */
    public boolean activateStyle(org.docx4j.wml.Style s) {

    	PropertyResolver packages = packagesResolverForAnEdit();
    	if (packages != null) return packages.activateStyle(s);
    	return activateStyle(s, true);

    }

    /**
     * {@link #activateStyle(org.docx4j.wml.Style)} for a reader (an exporter's preprocess step, which gives its
     * working copy a synthetic style): the style goes into the styles this resolver is over, so where the package
     * has no styles part it goes into the styles held apart, and nothing is added to the package (CR-085 D3 (c)).
     *
     * @since 17.3.9
     */
    public boolean activateStyleForReading(org.docx4j.wml.Style s) {
    	return activateStyle(s, true);
    }

    private boolean activateStyle(org.docx4j.wml.Style s, boolean replace) {

    	Style existing = getLiveStyle(s.getStyleId());
    	if (existing!=null && !replace) return false;
    	addStyle(s, existing);
    	
    	// Now, check that what it is based on is present, and any linked style (Word might expect it to be there).
    	// These are ids: one the document has is that style's, else a known style's, which the document may have under
    	// another id
    	boolean result = true;
    	if (s.getBasedOn()!=null && getLiveStyle(s.getBasedOn().getVal())==null && !standsWithoutNormalTable(s)) {
    		String basedOn = knownStyleInDocument(s.getBasedOn().getVal());
    		if (basedOn==null) result = false;
    		else s.getBasedOn().setVal(basedOn);
    	}
    	if (s.getLink()!=null && getLiveStyle(s.getLink().getVal())==null) {
    		String link = knownStyleInDocument(s.getLink().getVal());
    		if (link==null) result = false;
    		else s.getLink().setVal(link);
    	}
    	return result;
    }

    private void addStyle(Style s, Style replaces) {

    	synchronized (styles.getStyle()) { // the lock a scan takes (getLiveStyle)
    		if (replaces!=null) {
    			// Remove existing entry
    			styles.getStyle().remove(replaces);
    		}
    		// Add it
    		// .. to the JAXB object
    		styles.getStyle().add(s);
    		// .. here
    		liveStyles.put(s.getStyleId(), s);
    	}
    	basedOnChains.clear();
    	stylePositions = null;
    }
    
    public org.docx4j.wml.Style getStyle(String styleId) {

    	return getLiveStyle(styleId);
    }
	
}
