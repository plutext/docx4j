package org.docx4j.fonts;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import org.junit.Test;

/**
 * All four faces of a substitute family must be found, not just the regular one.
 *
 * <p>{@code MicrosoftFontsRegistry} knows only Microsoft's own families, so for every
 * substitute {@code Mapper} reaches outside that table - DejaVu Sans, Noto Sans, P052,
 * Carlito, Caladea, the Liberation and URW families - {@code getBoldForm} and
 * {@code getItalicForm} returned null.  {@code FopConfigUtil} then declared the family to
 * FOP as the regular file with {@code simulate-style="true"}, so FOP synthesised the bold
 * by re-stroking the regular glyphs: the ink looked bold, but every advance width was the
 * regular face's.  Measured against Word's own PDFs of five corpus documents, bold text
 * came out 11-18% narrow ("Partita IVA" 42.2pt against Word's 49.6), while the regular
 * weight of the same documents measured 0.9996 of Word's; a centred Verdana title was
 * 240.0pt against Word's 270.7, and is 269.8 now.</p>
 *
 * <p>The faces are found by the family's own name ("DejaVu Sans" + " Bold") and, failing
 * that, by file name, since a whole URW family reports one name and is told apart only by
 * its file (P052-Roman.otf -> P052-Bold.otf).</p>
 *
 * <p>A family MicrosoftFonts.xml <em>does</em> know is resolved by that entry's filenames
 * instead - and until 17.3.8 a Mac gave up wherever the entry had no {@code mac} filename,
 * never trying the ordinary one, which is the filename a font from docx4j's own jars (or a
 * Linux package) keeps on every OS.  Carlito's entry names carlito-bold.ttf and no mac
 * file, so on a Mac the whole crosextra family lost its real bold and italic, and a
 * chart's bold Calibri labels were drawn in Carlito's regular face (ChartBoxFoTest).
 * The jar fonts are this module's dependencies, so {@link #installed} discovers them where
 * the machine's own fonts don't answer: skipped, these tests missed exactly that bug.</p>
 *
 * @since 17.1.0
 */
public class SubstituteFamilyFacesTest {

	private static PhysicalFont installed(String name) throws Exception {
		PhysicalFonts.discoverPhysicalFonts();
		PhysicalFont pf = PhysicalFonts.get(name);
		if (pf == null) {
			PhysicalFonts.discoverJarFonts(); // docx4j's font jars (liberation, croscore, crosextra)
			pf = PhysicalFonts.get(name);
		}
		return pf;
	}

	/** Liberation Sans is the one family a machine with only the Liberation jar has, so
	 *  this is the case that must hold everywhere. */
	@Test
	public void liberationSansHasItsBoldAndItalic() throws Exception {
		PhysicalFont regular = installed("Liberation Sans");
		assumeTrue("Liberation Sans is not installed", regular != null);
		assertFace("Liberation Sans bold", PhysicalFonts.getBoldForm(regular), regular, "bold");
		assertFace("Liberation Sans italic", PhysicalFonts.getItalicForm(regular), regular, "italic");
		assertFace("Liberation Sans bold italic", PhysicalFonts.getBoldItalicForm(regular), regular,
				"bolditalic");
	}

	/**
	 * Carlito is the Calibri substitute, and stands in for the crosextra families.  It is
	 * also the family whose MicrosoftFonts.xml entry has filenames but no {@code mac} ones,
	 * so this is the case a Mac used to answer "no such face" for; the crosextra jar is this
	 * module's dependency, so no skipping - absence is the failure, on every OS.
	 */
	@Test
	public void carlitoHasItsBoldFace() throws Exception {
		PhysicalFont regular = installed("Carlito Regular");
		assertNotNull("Carlito (docx4j-export-fo-fonts-crosextra) was not discovered", regular);
		assertFace("Carlito bold", PhysicalFonts.getBoldForm(regular), regular, "bold");
		assertFace("Carlito italic", PhysicalFonts.getItalicForm(regular), regular, "italic");
		assertFace("Carlito bold italic", PhysicalFonts.getBoldItalicForm(regular), regular,
				"bolditalic");
	}

	/** DejaVu Sans stands in for Verdana, and calls its italic "Oblique". */
	@Test
	public void dejaVuSansHasItsBoldAndOblique() throws Exception {
		PhysicalFont regular = installed("DejaVu Sans");
		assumeTrue("DejaVu Sans is not installed", regular != null);
		assertFace("DejaVu Sans bold", PhysicalFonts.getBoldForm(regular), regular, "bold");
		assertFace("DejaVu Sans oblique", PhysicalFonts.getItalicForm(regular), regular, "oblique");
	}

	/** A family whose faces all report one name: only the file tells them apart. */
	@Test
	public void aUrwFamilyIsFoundByItsFileName() throws Exception {
		PhysicalFont regular = installed("P052");
		assumeTrue("the URW base 35 (ghostscript-fonts) is not installed", regular != null);
		assertFace("P052 bold", PhysicalFonts.getBoldForm(regular), regular, "bold");
	}

	/** Not any old font: a face which really has no bold must still report none. */
	@Test
	public void aFamilyWithNoSuchFaceStillGetsNone() throws Exception {
		PhysicalFonts.discoverPhysicalFonts();
		PhysicalFont symbol = PhysicalFonts.getSymbolFont();
		assumeTrue("no Symbol substitute", symbol != null);
		PhysicalFont bold = PhysicalFonts.getBoldForm(symbol);
		if (bold != null) {
			assertTrue("a bold face was invented for " + symbol.getName() + ": " + bold.getEmbeddedURI(),
					bold.getEmbeddedURI().toString().toLowerCase().contains("bold")
					|| bold.getEmbeddedURI().toString().toLowerCase().contains("bd")
					|| bold.getEmbeddedURI().toString().toLowerCase().contains("demi"));
		}
	}

	private static void assertFace(String what, PhysicalFont face, PhysicalFont regular, String style) {
		assertNotNull(what + " was not found", face);
		assertTrue(what + " resolved to the regular file " + face.getEmbeddedURI(),
				!face.getEmbeddedURI().equals(regular.getEmbeddedURI()));
		String file = face.getEmbeddedURI().toString().toLowerCase();
		String expected = "bolditalic".equals(style) ? "bold" : style;
		assertTrue(what + " resolved to " + file,
				file.contains(expected) || file.contains("bd") || file.contains("ita")
					|| file.contains("obli") || file.contains("demi"));
	}
}
