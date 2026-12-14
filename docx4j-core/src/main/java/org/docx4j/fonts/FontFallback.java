/*
 *  Copyright 2007-2026, Plutext Pty Ltd.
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

 */
package org.docx4j.fonts;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Choosing a physical font for a document font we have no mapping for.
 *
 * <p>Until 17.0.5 an unmapped font fell back to whatever the document's default
 * font mapped to, which consults neither the font's class (a sans standing in for
 * a serif, or the other way about) nor whether the substitute can render the
 * characters at all: Georgian text in a font the box lacks came out as a row of
 * notdef boxes even where the box had Noto Sans Georgian installed.</p>
 *
 * <p>Its users:</p>
 * <ul>
 * <li>{@link Mapper#addClassBasedSubstitutes} maps what is left unmapped after the
 *     metrically-compatible table and the document's own w:altName, so that the
 *     substitute is declared to FOP with everything else;</li>
 * <li>{@link RunFontSelector} as a last resort during conversion, per coverage group
 *     (a script, or the symbol and emoji blocks);</li>
 * <li>{@link #classOf} also answers "does docx4j know this family at all?"
 *     ({@link Mapper#isKnownFamily}), and supplies the generic class the HTML
 *     font-family stack ends with (serif, sans-serif, monospace).</li>
 * </ul>
 *
 * <p>Class information comes from FontSubstitutions.xml (the file
 * {@link BestMatchingMapper} uses for its explicit substitutions), falling back to
 * a heuristic on the font's name.</p>
 *
 * @since 17.0.5
 */
public class FontFallback {

	protected static Logger log = LoggerFactory.getLogger(FontFallback.class);

	/** The broad classes a stand-in can preserve. */
	public enum FontClass { SERIF, SANS, MONO, UNKNOWN }

	/** Scripts which do not identify a font of their own: no installed face is named
	 *  after them, so {@link #scriptWord} has nothing to look for and
	 *  {@link #warnNoCoverage} nothing to name. */
	private static final Set<Character.UnicodeScript> LATINISH = new LinkedHashSet<Character.UnicodeScript>(
			Arrays.asList(Character.UnicodeScript.LATIN, Character.UnicodeScript.COMMON,
					Character.UnicodeScript.INHERITED, Character.UnicodeScript.GREEK,
					Character.UnicodeScript.CYRILLIC, Character.UnicodeScript.UNKNOWN));

	/**
	 * Scripts every conventional stand-in covers, so that text using only these needs no
	 * coverage check at all.
	 *
	 * <p>Greek and Cyrillic are <b>not</b> among them, although they were until 17.1.0.
	 * A metric-compatible clone is chosen for its advance widths, and several of them
	 * carry the Latin alphabet alone: Caladea, which stands in for Cambria, has no Greek
	 * and no Cyrillic at all.  Measured on a Greek document set in Cambria, 48% of the
	 * glyphs painted were notdef, on 68 Word pages, while Carlito - already loaded for
	 * the same document's Calibri - covers both scripts.  Skipping the check for them
	 * meant the per-script pass ({@link RunFontSelector} glyph fallback) never ran on the
	 * text that most needed it.</p>
	 */
	private static final Set<Character.UnicodeScript> ALWAYS_COVERED = new LinkedHashSet<Character.UnicodeScript>(
			Arrays.asList(Character.UnicodeScript.LATIN, Character.UnicodeScript.COMMON,
					Character.UnicodeScript.INHERITED, Character.UnicodeScript.UNKNOWN));

	/** Whether a font used only with these code points needs a coverage-driven substitute
	 *  (as opposed to one chosen on class alone). */
	public static boolean needsCoverage(int[] codePoints) {
		if (codePoints==null) return false;
		for (int cp : codePoints) {
			if (isSymbol(cp) || isEmoji(cp)) return true;
			if (isEastAsianForm(cp)) return true;
			if (!ALWAYS_COVERED.contains(scriptOf(cp))) return true;
		}
		return false;
	}

	/**
	 * The East Asian punctuation and form blocks, which are
	 * {@code Character.UnicodeScript.COMMON} - a fullwidth comma U+FF0C, an ideographic
	 * comma U+3001, a fullwidth colon U+FF1A - and which a Latin face does not have.
	 *
	 * <p>Being COMMON they counted as always covered, so a span holding one of them alone
	 * - a run of its own, which is how a document commonly writes the punctuation between
	 * two East Asian runs - never reached the coverage pass at all, and stayed in the
	 * Latin substitute its East Asian document font had been given.  FOP then painted its
	 * {@code NOT_FOUND} glyph: measured on a corpus document whose East Asian font is not
	 * installed here, 25 fullwidth commas came out as <code>#</code> on the page and in
	 * the text layer both.  This is the same case the symbol blocks were given a group of
	 * their own for in 17.1.0 (see {@link #isSymbol}).</p>
	 *
	 * <p>U+2E80-U+33FF is the radicals, Kangxi, CJK punctuation, kana, bopomofo, Hangul
	 * compatibility jamo, strokes and the enclosed/compatibility blocks; U+FE10-U+FE4F the
	 * vertical and compatibility forms; U+FF00-U+FFEF the halfwidth and fullwidth ones.
	 * The characters of these blocks which a span's own font <em>does</em> cover keep it,
	 * as every other character does, so this only lets the pass look.</p>
	 *
	 * @since 17.2.0
	 */
	public static boolean isEastAsianForm(int cp) {
		return (cp>=0x2E80 && cp<=0x33FF)
				|| (cp>=0xFE10 && cp<=0xFE4F)
				|| (cp>=0xFF00 && cp<=0xFFEF);
	}

	/** U+1F000-U+1FAFF, the emoji blocks (COMMON, like the symbols, and like them a
	 *  group of their own so the text beside one keeps its font).  @since 17.2.0 */
	public static boolean isEmoji(int cp) {
		return cp>=0x1F000 && cp<=0x1FAFF;
	}

	/**
	 * U+2190-U+2BFF, the symbol blocks: Arrows, Mathematical Operators, Miscellaneous
	 * Technical, Box Drawing, Block Elements, Geometric Shapes, Miscellaneous Symbols,
	 * Dingbats, Braille and the supplemental arrow/maths blocks.
	 *
	 * <p>Every one of them is {@code Character.UnicodeScript.COMMON}, so the coverage
	 * pass - which asks only about scripts a Latin font may not carry - passed straight
	 * over them, and a text font which lacks the glyph got no substitute at all and FOP
	 * painted its {@code NOT_FOUND} glyph, <code>#</code>.  They are their own class
	 * here rather than COMMON, so that the space and the digits beside an arrow are not
	 * dragged into the symbol font with it (a character the span's own font can draw keeps
	 * it, and an uncovered shared one follows its neighbours' substitute; see the coverage
	 * pass's rule in {@code RunFontSelector.glyphFallback}).</p>
	 *
	 * @since 17.1.0
	 */
	public static boolean isSymbol(int cp) {
		return cp>=0x2190 && cp<=0x2BFF;
	}

	/** The key the coverage pass groups a code point under: its script, except that the
	 *  symbol blocks are their own group.  @since 17.1.0 */
	public static String coverageGroupOf(int cp) {
		if (isSymbol(cp)) return SYMBOL_GROUP;
		if (isEmoji(cp)) return EMOJI_GROUP;
		return scriptOf(cp).name();
	}

	public static final String SYMBOL_GROUP = "SYMBOL";
	/** @since 17.2.0 */
	public static final String EMOJI_GROUP = "EMOJI";

	public static Character.UnicodeScript scriptOf(int cp) {
		try {
			return Character.UnicodeScript.of(cp);
		} catch (IllegalArgumentException e) {
			return Character.UnicodeScript.UNKNOWN;
		}
	}

	// ---- FontSubstitutions.xml

	private static Map<String, org.docx4j.fonts.substitutions.FontSubstitutions.Replace> substitutions;

	/** The FontSubstitutions.xml entry for this font name, or null.  Keys there are the
	 *  font's name lower-cased with spaces and punctuation removed. */
	private static synchronized org.docx4j.fonts.substitutions.FontSubstitutions.Replace entryFor(String documentFontName) {

		if (documentFontName==null) return null;
		if (substitutions==null) {
			substitutions = new HashMap<String, org.docx4j.fonts.substitutions.FontSubstitutions.Replace>();
			try {
				jakarta.xml.bind.JAXBContext jc = jakarta.xml.bind.JAXBContext.newInstance(
						"org.docx4j.fonts.substitutions", FontFallback.class.getClassLoader());
				jakarta.xml.bind.Unmarshaller u = jc.createUnmarshaller();
				u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
				java.io.InputStream is = org.docx4j.utils.ResourceUtils.getResource(
						"org/docx4j/fonts/substitutions/FontSubstitutions.xml");
				org.docx4j.fonts.substitutions.FontSubstitutions fs
						= (org.docx4j.fonts.substitutions.FontSubstitutions)u.unmarshal(is);
				for (org.docx4j.fonts.substitutions.FontSubstitutions.Replace r : fs.getReplace()) {
					if (r.getName()!=null) substitutions.put(key(r.getName()), r);
				}
			} catch (Exception e) {
				log.warn("Couldn't read FontSubstitutions.xml: " + e.getMessage());
			}
		}
		org.docx4j.fonts.substitutions.FontSubstitutions.Replace r = substitutions.get(key(documentFontName));
		if (r!=null) return r;

		/* FontSubstitutions.xml knows font families, not the foundry and weight suffixes a
		 * document adds to them ("Calisto MT", "Segoe UI Light"), so try the family. */
		String[] words = documentFontName.trim().split("\\s+");
		for (int drop=1; drop<words.length; drop++) {
			StringBuilder sb = new StringBuilder();
			for (int i=0; i<words.length-drop; i++) sb.append(words[i]);
			r = substitutions.get(key(sb.toString()));
			if (r!=null) return r;
		}
		return null;
	}

	/** The short key convention FontSubstitutions.xml uses. */
	private static String key(String fontName) {
		StringBuilder sb = new StringBuilder(fontName.length());
		for (int i=0; i<fontName.length(); i++) {
			char c = fontName.charAt(i);
			if (Character.isLetterOrDigit(c)) sb.append(Character.toLowerCase(c));
		}
		return sb.toString();
	}

	/** Whether FontSubstitutions.xml calls this font condensed (Arial Narrow and the like):
	 *  no ordinary stand-in has its widths, and the corpus showed the document default is
	 *  the lesser evil, so these are deliberately left unmapped. */
	public static boolean isCondensed(String documentFontName) {
		org.docx4j.fonts.substitutions.FontSubstitutions.Replace r = entryFor(documentFontName);
		if (r!=null && r.getFontWidth()!=null && r.getFontWidth().toLowerCase().contains("condensed")) return true;
		String n = documentFontName==null ? "" : documentFontName.toLowerCase();
		return n.contains("narrow") || n.contains("condensed");
	}

	/**
	 * Families measured to be better off falling back to the document default than to a
	 * stand-in of their own class, because the stand-in's widths are further from theirs
	 * than the default's are.  (Condensed faces are the other such case; see
	 * {@link #isCondensed}.)  Kept short and evidence-based: each entry cost line parity
	 * on a real document when it was substituted.
	 */
	private static boolean leaveUnmapped(String documentFontName) {
		if (documentFontName==null) return false;
		String n = documentFontName.toLowerCase();
		// Lato is a narrow humanist sans; Arimo/Liberation Sans (Arial's widths) set a
		// Lato document a page longer than the document default did
		if (n.startsWith("lato")) return true;
		/* A PostScript name (TimesNewRomanPS-BoldMT, MyriadPro-Regular): no system has a
		 * family by that name, so Word doesn't resolve it either and falls back to the
		 * document default - and matching Word here means doing the same.  Measured: the
		 * class-correct substitute was further from Word's line breaks than the default. */
		return POSTSCRIPT_NAME.matcher(n).matches();
	}

	/** Whether this family is one docx4j deliberately leaves to the document default rather
	 *  than standing in for it: a condensed face, or one of the measured exceptions above.
	 *  Such a family is not Word-defaulted either ({@link Mapper#isKnownFamily}), the
	 *  measurement which put it here being that the document default beat a stand-in.
	 *  @since 17.2.0 */
	static boolean leftToTheDocumentDefault(String documentFontName) {
		return isCondensed(documentFontName) || leaveUnmapped(documentFontName);
	}

	private static final java.util.regex.Pattern POSTSCRIPT_NAME = java.util.regex.Pattern.compile(
			".+-(bold|italic|bolditalic|regular|roman|light|medium|semibold|demibold|black|oblique)(mt|ps)?");

	/** The font's class, from FontSubstitutions.xml where it knows the font, else from its name. */
	public static FontClass classOf(String documentFontName) {

		FontClass fromTable = classFromSubstitutionsTable(documentFontName);
		return fromTable!=null ? fromTable : classFromName(documentFontName);
	}

	/** The class FontSubstitutions.xml gives this font, or null where it doesn't say. */
	private static FontClass classFromSubstitutionsTable(String documentFontName) {

		org.docx4j.fonts.substitutions.FontSubstitutions.Replace r = entryFor(documentFontName);
		if (r==null || r.getFontType()==null) return null;
		String type = r.getFontType().toLowerCase();
		// CJK, Symbol, Special, Decorative and Script faces have no stand-in of "their class"
		if (type.contains("cjk") || type.contains("symbol") || type.contains("special")
				|| type.contains("decorative") || type.contains("script") || type.contains("ctl")) {
			return FontClass.UNKNOWN;
		}
		if (type.contains("fixed") || type.contains("typewriter")) return FontClass.MONO;
		if (type.contains("sansserif")) return FontClass.SANS;
		if (type.contains("serif")) return FontClass.SERIF;
		return null;
	}

	/** Whether FontSubstitutions.xml knows this font and gives it no Latin class on purpose: a CJK, symbol,
	 *  special, decorative, script or complex-script face ({@link #classFromSubstitutionsTable}).  @since 17.3.9 */
	static boolean classlessOnPurpose(String documentFontName) {
		return classFromSubstitutionsTable(documentFontName)==FontClass.UNKNOWN;
	}

	/** The class to stand in for: the table's word, else what the name says for certain.
	 *  Package-private since 17.2.0 so a CLASS decision can name it (CR-017 phase 1). */
	static FontClass substitutionClass(String documentFontName) {

		FontClass fromTable = classFromSubstitutionsTable(documentFontName);
		return fromTable!=null ? fromTable : classFromName(documentFontName, false);
	}

	static FontClass classFromName(String documentFontName) {
		return classFromName(documentFontName, true);
	}

	/**
	 * Sans is tested before serif, so that "HelveticaNeue LT 55 Roman" is a sans.
	 *
	 * @param generic whether a name which only ends in "Sans" or "Serif" counts.  It does
	 *                when the question is what class an installed font is (Liberation
	 *                Sans, DejaVu Serif), but not when it is whether to stand in for a
	 *                document font: measured, that guess was worth less than the document
	 *                default (Gill Sans, a narrow humanist face, in Arimo's widths).
	 */
	static FontClass classFromName(String documentFontName, boolean generic) {

		if (documentFontName==null) return FontClass.UNKNOWN;
		String n = documentFontName.toLowerCase();
		// A list of families as the name (a CSS font-family value an HTML converter wrote into w:rFonts:
		// '"Calibri", Arial, sans-serif') is one name to Word, and one it does not have: it does not read
		// the list, and draws the font as any other it cannot find (measured on Word for Mac, round fonts3
		// fa33: Cambria with no fontTable entry, where the "calibri" in the name had given a sans stand-in).
		// @since 17.3.9
		if (!generic && n.indexOf(',')>=0) return FontClass.UNKNOWN;
		// the open substitutes first, since a stand-in's own class is asked for as often
		// as a document font's (Cousine is Courier New's, Tinos Times New Roman's)
		for (String mono : new String[] { "cousine", "monospace", "courier", "consol", "typewriter",
				"terminal", "fixedsys", "inconsolata", "menlo", "andale mono" }) {
			if (n.contains(mono)) return FontClass.MONO;
		}
		// "mono" only as a word: Monotype Corsiva is a script face, not a monospace one.  And (but for
		// Andale Mono above, a face macOS and older Windows ship) only where
		// the question is what class an installed face is: a document font no table knows, with "Mono" in
		// its name, is drawn by Word as any other font it cannot find (Cambria with no fontTable entry:
		// measured on Word for Mac, round fonts3 fa32, where this gave Cousine).  @since 17.3.9
		if (generic) for (String word : n.split("[^a-z0-9]+")) {
			if (word.equals("mono")) return FontClass.MONO;
		}
		// NB no bare "gothic": in a Microsoft font name it is as often Japanese (MS
		// Gothic, Yu Gothic) as it is a sans (Century Gothic, which FontSubstitutions.xml
		// knows).  "urw gothic" is the whole family name of the Avant Garde clone in the
		// URW base 35, which Century Gothic substitutes to, so it is not ambiguous.
		for (String sans : new String[] { "arimo", "carlito", "cantarell", "helvetica", "arial",
				"urw gothic", "selawik",
				"verdana", "tahoma", "segoe", "gadugi", "trebuchet", "calibri", "grotesk",
				"grotesque", "futura", "frutiger", "myriad", "univers", "avenir", "lato", "roboto",
				"franklin", "open sans" }) {
			if (n.contains(sans)) return FontClass.SANS;
		}
		// "p052" and "c059" are the whole family names of the Palatino and Century
		// Schoolbook clones in the URW base 35 (Georgia, Book Antiqua and Palatino
		// Linotype substitute to P052), so nothing in their names says "serif"; nor does
		// "gelasio", Georgia's measured clone (CR-017 phase 5), or "selawik" above,
		// Segoe UI's.
		for (String serif : new String[] { "tinos", "caladea", "charter", "times", "georgia",
				"gelasio",
				"garamond", "palatino", "p052", "c059", "bookman", "book antiqua", "cambria",
				"constantia", "century", "baskerville", "caslon", "utopia", "minion", "sylfaen",
				"roman" }) {
			if (n.contains(serif)) return FontClass.SERIF;
		}
		if (generic) {
			if (n.contains("sans")) return FontClass.SANS;
			if (n.contains("serif")) return FontClass.SERIF;
		}
		return FontClass.UNKNOWN;
	}

	/** The families FontSubstitutions.xml offers for this font, in its order. */
	private static List<String> substituteNames(String documentFontName) {
		org.docx4j.fonts.substitutions.FontSubstitutions.Replace r = entryFor(documentFontName);
		List<String> result = new ArrayList<String>();
		if (r==null || r.getSubstFonts()==null) return result;
		for (String token : r.getSubstFonts().split(";")) {
			String t = key(token);
			if (t.length()>0) result.add(t);
		}
		return result;
	}

	/** Physical fonts under the short key convention, rebuilt when the discovered set grows. */
	private static Map<String, PhysicalFont> byKey = new HashMap<String, PhysicalFont>();
	private static int byKeySize = -1;

	private static synchronized PhysicalFont physicalFontByKey(String shortKey) {
		if (byKeySize != PhysicalFonts.getPhysicalFonts().size()) {
			byKey = new HashMap<String, PhysicalFont>();
			for (Map.Entry<String, PhysicalFont> e : PhysicalFonts.getPhysicalFonts().entrySet()) {
				byKey.put(key(e.getKey()), e.getValue());
			}
			byKeySize = PhysicalFonts.getPhysicalFonts().size();
		}
		return byKey.get(shortKey);
	}

	// ---- class defaults

	private static final String[] SANS_DEFAULTS = { "Arimo Regular", "Arimo", "Liberation Sans",
			"Nimbus Sans", "DejaVu Sans", "Noto Sans", "FreeSans" };
	private static final String[] SERIF_DEFAULTS = { "Tinos Regular", "Tinos", "Liberation Serif",
			"Nimbus Roman", "DejaVu Serif", "Noto Serif", "FreeSerif" };
	private static final String[] MONO_DEFAULTS = { "Cousine Regular", "Cousine", "Liberation Mono",
			"Nimbus Mono PS", "DejaVu Sans Mono", "Noto Mono", "FreeMono" };

	/** The faces tried when nothing of the document font's class covers the text, before
	 *  the sweep over everything installed ({@link #selectCovering}): the ones which
	 *  carry the most scripts. */
	private static final String[] WIDE_COVERAGE_FACES = { "Noto Sans", "Noto Serif", "DejaVu Sans",
			"DejaVu Serif", "FreeSerif", "FreeSans", "Arial Unicode MS" };

	/** The substitutes this class names for itself, rather than reading them from
	 *  {@code font-substitutes.xml}: the class defaults and the wide-coverage faces.
	 *  {@code FontSubstitutionTableTest} checks that the table's catalogue says where to
	 *  get each of them, so a report can act on any answer the package gives.
	 *  @since 17.2.0 */
	static List<String> namedSubstitutes() {
		List<String> names = new ArrayList<String>();
		for (FontClass fontClass : new FontClass[] { FontClass.SANS, FontClass.SERIF, FontClass.MONO }) {
			names.addAll(Arrays.asList(defaultsFor(fontClass)));
		}
		names.addAll(Arrays.asList(WIDE_COVERAGE_FACES));
		return names;
	}

	private static String[] defaultsFor(FontClass fontClass) {
		switch (fontClass) {
			case SANS: return SANS_DEFAULTS;
			case SERIF: return SERIF_DEFAULTS;
			case MONO: return MONO_DEFAULTS;
			default: return new String[0];
		}
	}

	/** The first of a class's default faces this machine has (Arimo, Tinos, Cousine and what follows them);
	 *  null for an unknown class or where it has none.  @since 17.3.9 */
	static PhysicalFont defaultFaceOf(FontClass fontClass) {
		if (fontClass==null) return null;
		for (String candidate : defaultsFor(fontClass)) {
			PhysicalFont pf = PhysicalFonts.get(candidate);
			if (pf!=null) return pf;
		}
		return null;
	}

	/**
	 * A physical font of this document font's class, without regard to what it can
	 * render.  Used where the characters in question are Latin (or Greek/Cyrillic),
	 * which any of these covers.
	 *
	 * @return null where the font's class is unknown, or is condensed (see
	 *         {@link #isCondensed}), or nothing of that class is installed
	 */
	public static PhysicalFont selectByClass(String documentFontName) {

		if (isCondensed(documentFontName) || leaveUnmapped(documentFontName)) return null;
		FontClass fontClass = substitutionClass(documentFontName);
		if (fontClass==FontClass.UNKNOWN) return null;

		// FontSubstitutions.xml's own list first: it is ordered by closeness
		for (String candidate : substituteNames(documentFontName)) {
			PhysicalFont pf = physicalFontByKey(candidate);
			if (pf!=null && classOf(pf.getName())==fontClass) return pf;
		}
		for (String candidate : defaultsFor(fontClass)) {
			PhysicalFont pf = PhysicalFonts.get(candidate);
			if (pf!=null) return pf;
		}
		return null;
	}

	// ---- coverage

	/** The first code point which is of a script of its own (not common or inherited), else the first. */
	private static int firstOfScript(int[] codePoints) {
		for (int cp : codePoints) {
			Character.UnicodeScript script = scriptOf(cp);
			if (script!=Character.UnicodeScript.COMMON && script!=Character.UnicodeScript.INHERITED
					&& script!=Character.UnicodeScript.UNKNOWN) return cp;
		}
		return codePoints[0];
	}

	/**
	 * The class which chooses Word's face for Arabic in a font with none ({@link #selectCovering}): the document
	 * font's by its name or FontSubstitutions.xml, else - the name saying nothing - by the PANOSE of the face
	 * of that name this machine has.
	 *
	 * @since 17.3.9
	 */
	static FontClass arabicFallbackClass(String documentFontName, FontClass byName, PhysicalFont own) {
		if (byName!=FontClass.UNKNOWN || own==null) return byName;
		// a symbol or CJK face is UNKNOWN on purpose (classFromSubstitutionsTable): only a name nothing knows
		if (entryFor(documentFontName)!=null) return byName;
		return classFromPanose(own.getPanose());
	}

	/**
	 * The class of a document font as it is drawn: by its name or FontSubstitutions.xml, else - the name saying
	 * nothing - of the face it is drawn in, by that face's PANOSE or its name.  So a font no table knows, which
	 * Word draws in Cambria ({@link Mapper#addWordDefaultSubstitutes}), is a serif.
	 *
	 * @param drawn the face the document font is mapped to; may be null
	 * @since 17.3.9
	 */
	static FontClass classAsDrawn(String documentFontName, PhysicalFont drawn) {
		FontClass byName = classOf(documentFontName);
		if (byName!=FontClass.UNKNOWN || drawn==null) return byName;
		if (entryFor(documentFontName)!=null) return byName; // a symbol or CJK face: UNKNOWN on purpose
		FontClass c = classFromPanose(drawn.getPanose());
		return c!=FontClass.UNKNOWN ? c : classOf(drawn.getName());
	}

	/**
	 * Word's face for Arabic in this document font, which has none: Arial for a sans face, Times New Roman for a
	 * serif one ({@link #arabicFallbackClass}), and under the Mac target Times New Roman for Helvetica; null
	 * where the class is not known.  See {@link #selectCovering(String, int[], PhysicalFont, boolean)}.
	 *
	 * @param face the face of that name on this machine, else the face the font is drawn in; may be null
	 * @since 17.3.9
	 */
	static String arabicFallbackFamily(String documentFontName, FontClass byName, PhysicalFont face, boolean mac) {
		if (mac && documentFontName!=null && documentFontName.trim().equalsIgnoreCase("Helvetica")) return "Times New Roman";
		FontClass arabicClass = arabicFallbackClass(documentFontName, byName, face);
		return arabicClass==FontClass.SANS ? "Arial" : arabicClass==FontClass.SERIF ? "Times New Roman" : null;
	}

	/**
	 * A Latin text face's class from its PANOSE classification (OS/2 table): monospaced by its proportion (9),
	 * else by its serif style - 2 to 10 the serifs (cove to rounded), 11 to 15 the sans serifs (normal to
	 * rounded).  UNKNOWN for any other family kind (script, decorative, symbol) and for a PANOSE which says
	 * "any" or "no fit".  Aptos is 2 11 0 4 2 2 2 2 2 4: a sans.
	 *
	 * @since 17.3.9
	 */
	static FontClass classFromPanose(org.docx4j.fonts.foray.font.format.Panose panose) {
		byte[] p = panose==null ? null : panose.getPanoseArray();
		if (p==null || p.length<4 || p[0]!=2) return FontClass.UNKNOWN;
		if (p[3]==9) return FontClass.MONO;
		if (p[1]>=11 && p[1]<=15) return FontClass.SANS;
		if (p[1]>=2 && p[1]<=10) return FontClass.SERIF;
		return FontClass.UNKNOWN;
	}

	/** Whether this font has a glyph for every one of these code points. */
	public static boolean covers(PhysicalFont pf, int[] codePoints) {
		if (pf==null || codePoints==null) return false;
		try {
			for (int cp : codePoints) {
				if (!GlyphCheck.hasCodepoint(pf, cp)) return false;
			}
		} catch (Exception e) {
			return false;
		}
		return true;
	}

	/**
	 * A physical font which can render these code points, preferring one of the
	 * document font's own class.
	 *
	 * <p>Order: the substitutes FontSubstitutions.xml lists for the font, then the
	 * class defaults, then the Noto/DejaVu face for the script, then any installed
	 * font which covers them.</p>
	 *
	 * @return null where nothing installed covers them (the caller keeps whatever it
	 *         would have done; {@link #warnNoCoverage} says so once)
	 */
	public static PhysicalFont selectCovering(String documentFontName, int[] codePoints) {
		return selectCovering(documentFontName, codePoints, null, false);
	}

	/**
	 * As {@link #selectCovering(String, int[])}, knowing the face the document font is drawn in and the target.
	 *
	 * <p>Arabic in a face with none, measured on Word for Mac 16.115.3 (round fonts3, probes ca: the font in
	 * every slot and in ascii and hAnsi alone, a plain run and an rtl one): Aptos and Verdana are drawn in
	 * Arial; Times New Roman, Cambria and Georgia in Times New Roman; <b>an absent face whose fontTable entry
	 * says roman</b> (so drawn in Cambria) in Times New Roman, where docx4j, knowing no class for the name, drew
	 * the machine's first covering face (SF Arabic) - the class is now the drawn face's where neither the name
	 * nor a face of that name gives one; an absent swiss face is drawn in Calibri, which has Arabic, so nothing
	 * falls back; and <b>Helvetica in Times New Roman</b>, under the Mac target alone: macOS's Helvetica has a
	 * PANOSE of zeros, so Word finds no sans class in it, where docx4j's table of names calls it a sans
	 * (Arial).  Geeza Pro draws its own Arabic.</p>
	 *
	 * @param drawn the face the document font is mapped to; null where not known
	 * @param mac whether the output follows Word for Mac
	 * @since 17.3.9
	 */
	public static PhysicalFont selectCovering(String documentFontName, int[] codePoints, PhysicalFont drawn, boolean mac) {

		if (codePoints==null || codePoints.length==0) return null;

		FontClass fontClass = classOf(documentFontName);

		List<PhysicalFont> candidates = new ArrayList<PhysicalFont>();
		for (String name : measuredForScript(documentFontName, codePoints)) {
			PhysicalFont pf = PhysicalFonts.get(name);
			if (pf!=null) candidates.add(pf);
		}
		/* Arabic in a face with none: Word's substitute keeps the class, Arial for a sans face and Times New
		 * Roman for a serif one, where the machine has them.  Measured: CR-016 probe fonts-hebrew-no-cs (Word
		 * for Windows; Arabic set in Liberation Sans is drawn in Arial, in Liberation Serif in Times New Roman),
		 * and bench document 5d848a2e1c (Word for Mac; Arabic in Aptos, no styles, theme or settings part:
		 * ArialMT, where docx4j on that Mac drew SF Arabic).  @since 17.3.9 */
		/* The class is the face's own where its name says nothing: Aptos, Word's default font since 2023 and the
		 * face of that bench document, is in no table of classes and has no class in its name, so the rule
		 * never met the document it names - on that Mac its Arabic was still drawn in SF Arabic, the first
		 * covering face the sweep over everything installed came to, with Arial there all along. */
		PhysicalFont own = PhysicalFonts.get(documentFontName);
		String arabic = arabicFallbackFamily(documentFontName, fontClass, own!=null ? own : drawn, mac);
		if (arabic!=null && Character.UnicodeScript.ARABIC.name().equals(coverageGroupOf(firstOfScript(codePoints)))) {
			PhysicalFont pf = PhysicalFonts.get(arabic);
			if (pf!=null) candidates.add(pf);
		}
		for (String name : substituteNames(documentFontName)) {
			PhysicalFont pf = physicalFontByKey(name);
			if (pf!=null) candidates.add(pf);
		}
		for (String name : defaultsFor(fontClass)) {
			PhysicalFont pf = PhysicalFonts.get(name);
			if (pf!=null) candidates.add(pf);
		}
		for (PhysicalFont pf : candidates) {
			if (covers(pf, codePoints)) return pf;
		}

		// Noto/DejaVu for the script, eg Noto Sans Georgian.  The script's own name is a
		// good filter on a Linux box, where the per-script Noto faces carry it.
		String scriptWord = scriptWord(codePoints);
		if (scriptWord!=null) {
			List<PhysicalFont> scriptFonts = new ArrayList<PhysicalFont>();
			for (Map.Entry<String, PhysicalFont> e : PhysicalFonts.getPhysicalFonts().entrySet()) {
				if (e.getKey().contains(scriptWord)) scriptFonts.add(e.getValue());
			}
			for (PhysicalFont pf : preferred(scriptFonts, fontClass)) {
				if (covers(pf, codePoints)) return pf;
			}
		}
		for (String name : WIDE_COVERAGE_FACES) {
			PhysicalFont pf = PhysicalFonts.get(name);
			if (pf!=null && covers(pf, codePoints)) return pf;
		}

		// Last resort: anything installed which covers them.
		for (PhysicalFont pf : preferred(new ArrayList<PhysicalFont>(PhysicalFonts.getPhysicalFonts().values()), fontClass)) {
			if (covers(pf, codePoints)) return pf;
		}
		return null;
	}

	/**
	 * Substitutes measured against Word's own PDFs for one document font in one script,
	 * where the ordinary class-based order picks a face whose widths are wrong.
	 *
	 * <p>A document font may need a different stand-in per script - the class defaults
	 * are chosen for Latin - and a script's first covering face is not necessarily its
	 * closest.  Measured: Sylfaen's Georgian in DejaVu Serif comes out 8.6% wide (a line
	 * Word ends at x=525.5 ran to 546.6, 21pt past its right edge; over 82 exact-match
	 * lines of another document the ratio is Word/ours 0.876), where DejaVu Serif
	 * Condensed measures 0.900 - the only Georgian-covering face within 3%.  Noto Serif
	 * Georgian is 0.999 of DejaVu Serif, i.e. no better.</p>
	 *
	 * <p>Sylfaen's <em>Cyrillic</em> has no such answer here: Caladea measures closest to
	 * it (1.0288 against Tinos's 1.041) but has no Cyrillic at all, so Tinos stands.</p>
	 *
	 * <p><b>Cambria's Greek</b> is the second entry, and a consequence of 17.1.0's rule
	 * that a metric substitute stands in only for the characters it can draw: Caladea,
	 * which is Cambria's metric twin in Latin, has no Greek at all, so Greek fell through
	 * to the document default serif.  Measured on 27 lines of a Greek document whose
	 * geometry is otherwise ours to 0.4pt, Word's Cambria-Bold is 1.0834 x Tinos-Bold;
	 * of the installed Greek-covering serifs P052 (URW's Palladio) measures 1.0281 - 5.1%
	 * short, against Tinos's 7.7% - and Noto Serif 1.1574 (+6.8%), C059 1.1706,
	 * DejaVu Serif 1.3643.  P052 is therefore preferred for Cambria's Greek; where it is
	 * not installed the order falls through to what it was.</p>
	 *
	 * <p><b>The symbol blocks</b>, U+2190-U+2BFF: the order Word's own substitute is
	 * chosen by, and the same order {@link PhysicalFonts#getWDingsFont} uses for a
	 * symbol-font bullet, so an arrow in a text font and the same arrow in a Wingdings
	 * bullet are drawn by the same face.  Word 2016 uses Segoe UI Symbol, which no Linux
	 * box has; of what is installed, Noto Sans Symbols 2 carries the geometric shapes,
	 * box drawing and dingbats, Noto Sans Symbols the arrows and maths, and DejaVu Sans
	 * is the wide net behind them.  (@since 17.1.0)</p>
	 *
	 * <p><b>The emoji blocks</b>: Word's face (CR-016 probe fonts-symbol-and-emoji (c)),
	 * then the monochrome faces a Linux box may have; Noto Color Emoji is bitmap-only
	 * (CBDT) and FOP cannot load it, so it never reaches {@link PhysicalFonts}.
	 * (@since 17.2.0)</p>
	 *
	 * <p>The rows themselves are {@code font-substitutes.xml}'s since 17.2.0
	 * ({@link FontSubstitutionTable}, CR-017 phase 0), so a report can cite them; this
	 * javadoc stays as the measurement record.</p>
	 *
	 * @since 17.1.0
	 */
	private static List<String> measuredForScript(String documentFontName, int[] codePoints) {

		/* The rows are font-substitutes.xml's since 17.2.0 (FontSubstitutionTable, CR-017
		 * phase 0); the measurements which chose them stay in the javadoc above.  A row
		 * applies where the text has a code point of its coverage group and the row is
		 * for this document font (or for every font, name="*"), and the rows are tried in
		 * the order the file lists them - the emoji faces, the symbol faces, then the
		 * per-font ones. */
		Set<String> groups = new LinkedHashSet<String>();
		for (int cp : codePoints) groups.add(coverageGroupOf(cp));

		List<String> result = new ArrayList<String>();
		for (FontSubstitutionTable.Row row : FontSubstitutionTable.scriptSubstitutes()) {
			if (!groups.contains(row.getScript())) continue;
			if (!row.matches(documentFontName)) continue;
			for (String name : row.substituteNames()) {
				if (!result.contains(name)) result.add(name);
			}
		}
		return result;
	}

	/** Regular weights before bold/italic/light variants, and the document font's class first. */
	private static List<PhysicalFont> preferred(List<PhysicalFont> fonts, final FontClass fontClass) {
		List<PhysicalFont> sorted = new ArrayList<PhysicalFont>(fonts);
		java.util.Collections.sort(sorted, new java.util.Comparator<PhysicalFont>() {
			public int compare(PhysicalFont a, PhysicalFont b) {
				int d = rank(a, fontClass) - rank(b, fontClass);
				if (d!=0) return d;
				return String.valueOf(a.getName()).compareTo(String.valueOf(b.getName()));
			}
		});
		return sorted;
	}

	private static int rank(PhysicalFont pf, FontClass fontClass) {
		String n = String.valueOf(pf.getName()).toLowerCase();
		int rank = 0;
		if (n.contains("bold") || n.contains("italic") || n.contains("oblique")
				|| n.contains("light") || n.contains("thin") || n.contains("black")
				|| n.contains("medium") || n.contains("semi") || n.contains("extra")) {
			rank += 4;
		}
		if (fontClass!=FontClass.UNKNOWN && classFromName(n)!=fontClass) rank += 2;
		if (!n.startsWith("noto") && !n.startsWith("dejavu") && !n.startsWith("free")) rank += 1;
		return rank;
	}

	/** The lower-case name a per-script font would carry, eg "georgian" - from the first
	 *  code point whose script is not shared with Latin. */
	private static String scriptWord(int[] codePoints) {
		for (int cp : codePoints) {
			Character.UnicodeScript script = scriptOf(cp);
			if (LATINISH.contains(script)) continue;
			return script.name().toLowerCase().replace('_', ' ');
		}
		return null;
	}

	// ---- warning once per font and script

	private static final Set<String> warned = ConcurrentHashMap.newKeySet();

	/**
	 * Say once, per document font and script, that nothing installed can render it -
	 * rather than once per glyph, which is what FOP would otherwise do.
	 */
	public static void warnNoCoverage(String documentFontName, int[] codePoints) {

		Character.UnicodeScript script = Character.UnicodeScript.UNKNOWN;
		int lowest = Integer.MAX_VALUE, highest = 0;
		for (int cp : codePoints) {
			Character.UnicodeScript s = scriptOf(cp);
			if (!LATINISH.contains(s)) script = s;
			if (cp<lowest) lowest = cp;
			if (cp>highest) highest = cp;
		}
		if (!warned.add(documentFontName + "/" + script)) return;
		log.warn("No installed font can render the " + script + " text this document sets in "
				+ documentFontName + " (U+" + Integer.toHexString(lowest).toUpperCase()
				+ "..U+" + Integer.toHexString(highest).toUpperCase()
				+ "); it will render as notdef.  Install a font for that script.");
	}

	private FontFallback() {}
}
