package org.docx4j.convert.out.mathml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;

import javax.xml.parsers.DocumentBuilderFactory;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.jaxb.Context;
import org.docx4j.math.CTOMath;
import org.docx4j.model.revisions.AuthorInks;
import org.docx4j.model.text.TextView;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.ResourceUtils;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * CR-010 / issue 348: tracked changes inside equations.  Word wraps math run
 * content in w:ins/w:del INSIDE m:r; before the schema fix, the wrapper and
 * everything in it (including the m:t) was dropped at unmarshal time —
 * silent data loss on a load/save round trip.
 */
public class MathTrackedChangesTest {

	private static final String NS =
			"xmlns:m=\"http://schemas.openxmlformats.org/officeDocument/2006/math\" "
			+ "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	// the shapes Word actually writes (from the CR-010 sample docx):
	// the whole run content - m:rPr, w:rPr, m:t - moves inside the wrapper
	private static final String OMATH_XML =
			"<m:oMath " + NS + ">"
			+ "<m:r><m:t>kept</m:t></m:r>"
			+ "<m:r><w:ins w:id=\"1\" w:author=\"a\" w:date=\"2026-09-01T12:43:00Z\">"
			+   "<m:rPr><m:sty m:val=\"p\"/></m:rPr>"
			+   "<w:rPr><w:rFonts w:ascii=\"Cambria Math\"/></w:rPr>"
			+   "<m:t>inserted</m:t></w:ins></m:r>"
			+ "<m:r><w:del w:id=\"2\" w:author=\"a\" w:date=\"2026-09-01T12:43:00Z\">"
			+   "<w:rPr><w:rFonts w:ascii=\"Cambria Math\"/></w:rPr>"
			+   "<m:t>deleted</m:t></w:del></m:r>"
			+ "</m:oMath>";

	private CTOMath unmarshal() throws Exception {
		return (CTOMath) XmlUtils.unwrap(
				XmlUtils.unmarshalString(OMATH_XML, Context.jc, CTOMath.class));
	}

	/** The model holds the wrappers and their content: nothing is lost. */
	@Test
	public void modelRoundTrips() throws Exception {
		CTOMath oMath = unmarshal();
		String xml = XmlUtils.marshaltoString(
				new org.docx4j.math.ObjectFactory().createOMath(oMath), true, Context.jc);
		assertTrue("w:ins wrapper lost", xml.contains("<w:ins "));
		assertTrue("w:del wrapper lost", xml.contains("<w:del "));
		assertTrue("inserted text lost", xml.contains(">inserted<"));
		assertTrue("deleted text lost", xml.contains(">deleted<"));
		assertTrue("author attribute lost", xml.contains("w:author=\"a\""));
		assertTrue("m:rPr inside the wrapper lost", xml.contains("m:val=\"p\""));
	}

	private static final String MML_NS = "http://www.w3.org/1998/Math/MathML";

	private static String visibleText(String xmlOrHtml) {
		return xmlOrHtml.replaceAll("<[^>]*>", "").replaceAll("\\s", "");
	}

	private static Document parse(String mathML) throws Exception {
		DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
		dbf.setNamespaceAware(true);
		return dbf.newDocumentBuilder().parse(
				new ByteArrayInputStream(mathML.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
	}

	/** The no-argument constructor reads the accepted view (public API behaviour since 17.0.5, issue #348). */
	@Test
	public void defaultConstructorReadsTheAcceptedView() throws Exception {
		String mathML = new OmmlToMathML().toMathMLString(unmarshal());
		String text = visibleText(mathML);
		assertTrue("kept text missing: " + text, text.contains("kept"));
		assertTrue("inserted math kept in accepted view: " + text, text.contains("inserted"));
		assertFalse("deleted math omitted in accepted view: " + text, text.contains("deleted"));
		assertFalse("default view has no revision mark: " + mathML,
				mathML.contains("menclose") || mathML.contains("mathcolor"));

		String reset = new OmmlToMathML(TextView.MARKUP).setView(null).toMathMLString(unmarshal());
		String resetText = visibleText(reset);
		assertTrue("inserted math kept after setView(null): " + resetText, resetText.contains("inserted"));
		assertFalse("deleted math omitted after setView(null): " + resetText, resetText.contains("deleted"));
		assertFalse("setView(null) resets to the accepted view: " + reset,
				reset.contains("menclose") || reset.contains("mathcolor"));
	}

	/** The markup view keeps both revisions and marks them as body revisions are marked. */
	@Test
	public void markupViewKeepsAndMarksInsertionsAndDeletions() throws Exception {
		String mathML = new OmmlToMathML(TextView.MARKUP).toMathMLString(unmarshal());
		String text = visibleText(mathML);
		assertTrue("kept text missing: " + text, text.contains("kept"));
		assertTrue("w:ins content missing from markup MathML: " + text, text.contains("inserted"));
		assertTrue("w:del content missing from markup MathML: " + text, text.contains("deleted"));

		assertFalse("the insertion underline leaves no underscore text: " + text,
				text.contains("_"));
		assertFalse("the insertion mark is not an munder: " + mathML,
				mathML.contains("<munder"));

		Document doc = parse(mathML);
		NodeList encloses = doc.getElementsByTagNameNS(MML_NS, "menclose");
		Element strike = null;
		Element underline = null;
		for (int i = 0; i < encloses.getLength(); i++) {
			Element e = (Element) encloses.item(i);
			if ("horizontalstrike".equals(e.getAttribute("notation"))) strike = e;
			if ("bottom".equals(e.getAttribute("notation"))) underline = e;
		}
		assertTrue("one deleted run struck through: " + mathML, strike != null);
		assertEquals("#FF0000", strike.getAttribute("mathcolor"));
		assertTrue("the stricken content is the deleted text: " + strike.getTextContent(),
				strike.getTextContent().contains("deleted"));
		assertTrue("an insertion has no underline mark: " + mathML, underline == null);
		Element inserted = coloured(doc, "#0000FF");
		assertTrue("inserted run drawn in the insertion colour: " + mathML, inserted != null);
		assertTrue("the coloured content is the inserted text: " + inserted.getTextContent(),
				inserted.getTextContent().contains("inserted"));
	}

	/** The first element carrying {@code mathcolor}, or null. */
	private static Element coloured(Document doc, String colour) {
		NodeList all = doc.getElementsByTagNameNS(MML_NS, "*");
		for (int i = 0; i < all.getLength(); i++) {
			Element e = (Element) all.item(i);
			if (colour.equals(e.getAttribute("mathcolor"))) return e;
		}
		return null;
	}

	/** The accepted-revisions view: ins in, del out. */
	@Test
	public void mathMLAcceptedRevisionsView() throws Exception {
		String mathML = new OmmlToMathML(TextView.ACCEPTED).toMathMLString(unmarshal());
		// letters are tokenised into per-character mi elements: compare text
		String text = visibleText(mathML);
		assertTrue(text, text.contains("kept"));
		assertTrue("w:ins content missing from MathML: " + text, text.contains("inserted"));
		assertFalse("w:del content rendered in MathML: " + text, text.contains("deleted"));
		assertFalse("accepted view has no revision mark: " + mathML,
				mathML.contains("horizontalstrike") || mathML.contains("mathcolor"));
	}

	/** The original view: del in, ins out. */
	@Test
	public void mathMLOriginalRevisionsView() throws Exception {
		String mathML = new OmmlToMathML(TextView.ORIGINAL).toMathMLString(unmarshal());
		String text = visibleText(mathML);
		assertTrue(text, text.contains("kept"));
		assertTrue("w:del content missing from original MathML: " + text, text.contains("deleted"));
		assertFalse("w:ins content rendered in original MathML: " + text, text.contains("inserted"));
		assertFalse("original view has no revision mark: " + mathML,
				mathML.contains("horizontalstrike") || mathML.contains("mathcolor"));
	}

	/** By author, both revisions take their author's ink from AuthorInks. */
	@Test
	public void markupViewUsesAuthorInks() throws Exception {
		AuthorInks inks = AuthorInks.of(Arrays.asList("a"), null, false);
		String mathML = new OmmlToMathML(TextView.MARKUP, inks).toMathMLString(unmarshal());
		String expected = "#" + inks.hex("a");
		assertEquals("#D13438", expected);
		Document doc = parse(mathML);
		NodeList encloses = doc.getElementsByTagNameNS(MML_NS, "menclose");
		boolean strike = false;
		boolean inserted = false;
		for (int i = 0; i < encloses.getLength(); i++) {
			Element e = (Element) encloses.item(i);
			if (expected.equals(e.getAttribute("mathcolor"))
					&& "horizontalstrike".equals(e.getAttribute("notation"))) strike = true;
			if ("bottom".equals(e.getAttribute("notation"))) inserted = true;
		}
		assertTrue("deleted run in the author's ink: " + mathML, strike);
		assertFalse("inserted run has no underline: " + mathML, inserted);
		Element coloured = coloured(doc, expected);
		assertTrue("inserted run in the author's ink: " + mathML,
				coloured != null && coloured.getTextContent().contains("inserted"));
	}

	private static final String STRUCTURES_XML =
			"<m:oMath " + NS + ">"
			+ "<m:rad><m:radPr><m:ctrlPr>"
			+   "<w:del w:id=\"11\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\"><w:rPr/></w:del>"
			+ "</m:ctrlPr></m:radPr><m:deg/><m:e>"
			+   "<m:r><w:del w:id=\"12\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\"><m:t>x</m:t></w:del></m:r>"
			+ "</m:e></m:rad>"
			+ "<m:phant><m:phantPr><m:ctrlPr>"
			+   "<w:ins w:id=\"13\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\"><w:rPr/></w:ins>"
			+ "</m:ctrlPr></m:phantPr><m:e>"
			+   "<m:r><w:ins w:id=\"14\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\"><m:t>y</m:t></w:ins></m:r>"
			+ "</m:e></m:phant>"
			+ "<m:f><m:fPr><m:ctrlPr>"
			+   "<w:del w:id=\"15\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\"><w:rPr/></w:del>"
			+ "</m:ctrlPr></m:fPr><m:num>"
			+   "<m:r><w:del w:id=\"16\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\"><m:t>1</m:t></w:del></m:r>"
			+ "</m:num><m:den>"
			+   "<m:r><w:del w:id=\"17\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\"><m:t>2</m:t></w:del></m:r>"
			+ "</m:den></m:f>"
			+ "</m:oMath>";

	private CTOMath unmarshalStructures() throws Exception {
		return (CTOMath) XmlUtils.unwrap(
				XmlUtils.unmarshalString(STRUCTURES_XML, Context.jc, CTOMath.class));
	}

	/** Structures deleted/inserted through m:ctrlPr follow the same three views. */
	@Test
	public void structuresFollowTheRevisionView() throws Exception {
		String markup = new OmmlToMathML(TextView.MARKUP).toMathMLString(unmarshalStructures());
		String text = visibleText(markup);
		assertTrue("deleted radical kept: " + text, text.contains("x"));
		assertTrue("inserted phantom kept: " + text, text.contains("y"));
		assertTrue("deleted fraction kept: " + text, text.contains("1") && text.contains("2"));
		assertEquals("each deleted run struck through: " + markup,
				3, count(markup, "notation=\"horizontalstrike\""));
		assertTrue("the radical sign and the fraction bar in the deletion colour, not struck: " + markup,
				markup.contains("<msqrt mathcolor=\"#FF0000\">") && markup.contains("<mfrac mathcolor=\"#FF0000\">"));
		assertFalse("an insertion has no underline mark: " + markup, markup.contains("notation=\"bottom\""));
		assertFalse("no stray underscore in the equation text: " + text, text.contains("_"));
		assertTrue("revision colours: " + markup,
				markup.contains("mathcolor=\"#FF0000\"") && markup.contains("mathcolor=\"#0000FF\""));

		String accepted = new OmmlToMathML(TextView.ACCEPTED).toMathMLString(unmarshalStructures());
		String acceptedText = visibleText(accepted);
		assertFalse("deleted radical omitted: " + acceptedText, acceptedText.contains("x"));
		assertTrue("inserted phantom kept: " + acceptedText, acceptedText.contains("y"));
		assertFalse("deleted fraction omitted: " + acceptedText,
				acceptedText.contains("1") || acceptedText.contains("2"));
		assertFalse("accepted has no mark: " + accepted,
				accepted.contains("horizontalstrike") || accepted.contains("mathcolor"));

		String original = new OmmlToMathML(TextView.ORIGINAL).toMathMLString(unmarshalStructures());
		String originalText = visibleText(original);
		assertTrue("deleted radical kept: " + originalText, originalText.contains("x"));
		assertFalse("inserted phantom omitted: " + originalText, originalText.contains("y"));
		assertTrue("deleted fraction kept: " + originalText,
				originalText.contains("1") && originalText.contains("2"));
		assertFalse("original has no mark: " + original,
				original.contains("horizontalstrike") || original.contains("mathcolor"));
	}

	private static int count(String s, String needle) {
		int n = 0, i = 0;
		while ((i = s.indexOf(needle, i)) >= 0) {
			n++;
			i += needle.length();
		}
		return n;
	}

	/** The number of MathML token elements (mi/mn/mo/mtext) carrying {@code class="<cls>"}. */
	private static int countMathTokensWithClass(String html, String cls) {
		java.util.regex.Matcher m = java.util.regex.Pattern.compile(
				"<(?:mi|mn|mo|mtext)\\b[^>]*\\bclass=\"" + cls + "\"").matcher(html);
		int n = 0;
		while (m.find()) {
			n++;
		}
		return n;
	}

	/** The HTML stylesheet marks math revisions with the CSS classes the review specifies. */
	private static void assertMathCssRules(String html) {
		assertTrue("stylesheet has the math .del rule: " + html, html.contains(
				"math .del { text-decoration: none; color: red; background: linear-gradient(currentColor, currentColor) no-repeat 0 55% / 100% 1px; }"));
		assertTrue("stylesheet has the math .ins rule: " + html, html.contains(
				"math .ins { background: #c0ffc0; }"));
		assertTrue("stylesheet has the structure symbols' rules: " + html, html.contains(
				"math .del-sym { color: red; } math .ins-sym { color: #008000; }")
				&& html.contains("math .del-sym > :not(.del), math .ins-sym > :not(.del) { color: initial; }"));
	}

	/** HTML leaves revision marks to its stylesheet, with no FO MathML menclose/mathcolor. */
	private static void assertNoFoMathMarks(String html) {
		assertFalse("HTML has no menclose: " + html, html.contains("menclose"));
		assertFalse("HTML has no mathcolor: " + html, html.contains("mathcolor"));
	}

	private static final String REPRO_P_XML =
			"<w:p " + NS + ">"
			+ "<w:del w:id=\"1\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+   "<w:r><w:delText xml:space=\"preserve\">Case 1: </w:delText></w:r>"
			+ "</w:del>"
			+ "<m:oMath>"
			+   "<m:r><w:del w:id=\"2\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+     "<w:rPr><w:rFonts w:ascii=\"Cambria Math\" w:hAnsi=\"Cambria Math\"/></w:rPr>"
			+     "<m:t>a+b</m:t>"
			+   "</w:del></m:r>"
			+ "</m:oMath>"
			+ "</w:p>";

	/** The upstream issue's reproduction paragraph, through the HTML conversion. */
	@Test
	public void reproductionParagraphIsDrawnWithTheDeletedMathStruckThrough() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getContent().add(
				(org.docx4j.wml.P) XmlUtils.unmarshalString(REPRO_P_XML, Context.jc, org.docx4j.wml.P.class));
		for (int flag : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			HTMLSettings settings = new HTMLSettings();
			settings.setOpcPackage(pkg);
			ByteArrayOutputStream os = new ByteArrayOutputStream();
			Docx4J.toHTML(settings, os, flag);
			String html = os.toString("UTF-8");
			String text = visibleText(html);
			assertTrue("deletion text drawn: " + text, text.contains("Case1:"));
			assertTrue("deleted formula drawn: " + text, text.contains("a+b"));
			assertEquals("deleted formula tokens marked .del: " + html,
					3, countMathTokensWithClass(html, "del"));
			assertNoFoMathMarks(html);
			assertMathCssRules(html);
		}
	}

	// ------------------------------------------------- whole equation in an outer revision

	private static final String OUTER_XML =
			"<w:p " + NS + ">"
			+ "<w:del w:id=\"1\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+   "<m:oMathPara><m:oMath>"
			+     "<m:r><m:t>DEL</m:t></m:r><m:r><m:t>MATH</m:t></m:r>"
			+     "<m:f><m:num><m:r><m:t>1</m:t></m:r></m:num><m:den><m:r><m:t>2</m:t></m:r></m:den></m:f>"
			+   "</m:oMath></m:oMathPara>"
			+ "</w:del>"
			+ "<w:ins w:id=\"2\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+   "<m:oMath>"
			+     "<m:r><m:t>INS</m:t></m:r><m:r><m:t>MATH</m:t></m:r>"
			+     "<m:f><m:num><m:r><m:t>1</m:t></m:r></m:num><m:den><m:r><m:t>2</m:t></m:r></m:den></m:f>"
			+   "</m:oMath>"
			+ "</w:ins>"
			+ "</w:p>";

	private static final String OUTER_MOVES_XML =
			"<w:p " + NS + ">"
			+ "<w:moveFrom w:id=\"3\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+   "<m:oMath><m:r><m:t>MOVEFROM</m:t></m:r></m:oMath>"
			+ "</w:moveFrom>"
			+ "<w:moveTo w:id=\"4\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+   "<m:oMath><m:r><m:t>MOVETO</m:t></m:r></m:oMath>"
			+ "</w:moveTo>"
			+ "</w:p>";

	private static final String OUTER_AND_INNER_XML =
			"<w:p " + NS + ">"
			+ "<w:del w:id=\"5\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+   "<m:oMath><m:r><w:ins w:id=\"6\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+     "<m:t>BOTHDEL</m:t></w:ins></m:r></m:oMath>"
			+ "</w:del>"
			+ "<w:ins w:id=\"7\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+   "<m:oMath><m:r><w:del w:id=\"8\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+     "<m:t>BOTHINS</m:t></w:del></m:r></m:oMath>"
			+ "</w:ins>"
			+ "</w:p>";

	private static final String OUTER_AND_INNER_VIEWS_XML =
			"<w:p " + NS + ">"
			+ "<w:del w:id=\"9\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+   "<m:oMath>"
			+     "<m:r><m:t>DELKEPT</m:t></m:r>"
			+     "<m:r><w:ins w:id=\"10\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+       "<m:t>DELINNERINS</m:t></w:ins></m:r>"
			+   "</m:oMath>"
			+ "</w:del>"
			+ "<w:ins w:id=\"11\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+   "<m:oMath>"
			+     "<m:r><m:t>INSKEPT</m:t></m:r>"
			+     "<m:r><w:del w:id=\"12\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+       "<m:t>INSINNERDEL</m:t></w:del></m:r>"
			+   "</m:oMath>"
			+ "</w:ins>"
			+ "</w:p>";

	private WordprocessingMLPackage paragraphPackage(String pXml) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getContent().add(
				(org.docx4j.wml.P) XmlUtils.unmarshalString(pXml, Context.jc, org.docx4j.wml.P.class));
		return pkg;
	}

	private String html(WordprocessingMLPackage pkg, int flag, TextView view) throws Exception {
		HTMLSettings settings = new HTMLSettings();
		settings.setOpcPackage(pkg);
		if (view != null) settings.setView(view);
		ByteArrayOutputStream os = new ByteArrayOutputStream();
		Docx4J.toHTML(settings, os, flag);
		return os.toString("UTF-8");
	}

	@Test
	public void outerRevisionMarkupInHtml() throws Exception {
		for (int flag : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String html = html(paragraphPackage(OUTER_XML), flag, TextView.MARKUP);
			String text = visibleText(html);
			assertTrue("deleted formula drawn: " + text, text.contains("DELMATH"));
			assertTrue("inserted formula drawn: " + text, text.contains("INSMATH"));
			assertEquals("deleted formula tokens marked .del: " + html,
					9, countMathTokensWithClass(html, "del"));
			assertEquals("inserted formula tokens marked .ins: " + html,
					9, countMathTokensWithClass(html, "ins"));
			assertNoFoMathMarks(html);
			assertMathCssRules(html);
			assertFalse("insertion mark leaves no stray underscore: " + text, text.contains("_"));
		}
	}

	@Test
	public void outerRevisionViewsInHtml() throws Exception {
		for (int flag : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String accepted = html(paragraphPackage(OUTER_XML), flag, TextView.ACCEPTED);
			String acceptedText = visibleText(accepted);
			assertTrue("accepted keeps the inserted formula: " + acceptedText, acceptedText.contains("INSMATH"));
			assertFalse("accepted hides the deleted formula: " + acceptedText, acceptedText.contains("DELMATH"));
			assertNoFoMathMarks(accepted);
			assertEquals("accepted equation has no revision token class: " + accepted,
					0, countMathTokensWithClass(accepted, "del") + countMathTokensWithClass(accepted, "ins"));

			String original = html(paragraphPackage(OUTER_XML), flag, TextView.ORIGINAL);
			String originalText = visibleText(original);
			assertTrue("original keeps the deleted formula: " + originalText, originalText.contains("DELMATH"));
			assertFalse("original hides the inserted formula: " + originalText, originalText.contains("INSMATH"));
			assertNoFoMathMarks(original);
			assertEquals("original equation has no revision token class: " + original,
					0, countMathTokensWithClass(original, "del") + countMathTokensWithClass(original, "ins"));
		}
	}

	@Test
	public void outerMovesInHtml() throws Exception {
		for (int flag : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String markup = html(paragraphPackage(OUTER_MOVES_XML), flag, TextView.MARKUP);
			String text = visibleText(markup);
			assertTrue("moved-from formula drawn: " + text, text.contains("MOVEFROM"));
			assertTrue("moved-to formula drawn: " + text, text.contains("MOVETO"));
			assertEquals("moved-from formula tokens marked .del: " + markup,
					8, countMathTokensWithClass(markup, "del"));
			assertEquals("moved-to formula tokens marked .ins: " + markup,
					6, countMathTokensWithClass(markup, "ins"));
			assertNoFoMathMarks(markup);
			assertMathCssRules(markup);
			assertFalse("move mark leaves no stray underscore: " + text, text.contains("_"));

			String acceptedHtml = html(paragraphPackage(OUTER_MOVES_XML), flag, TextView.ACCEPTED);
			String accepted = visibleText(acceptedHtml);
			assertTrue("accepted keeps the moved-to formula: " + accepted, accepted.contains("MOVETO"));
			assertFalse("accepted hides the moved-from formula: " + accepted, accepted.contains("MOVEFROM"));
			assertEquals("accepted move equation has no token class: " + acceptedHtml, 0,
					countMathTokensWithClass(acceptedHtml, "del") + countMathTokensWithClass(acceptedHtml, "ins"));

			String originalHtml = html(paragraphPackage(OUTER_MOVES_XML), flag, TextView.ORIGINAL);
			String original = visibleText(originalHtml);
			assertTrue("original keeps the moved-from formula: " + original, original.contains("MOVEFROM"));
			assertFalse("original hides the moved-to formula: " + original, original.contains("MOVETO"));
			assertEquals("original move equation has no token class: " + originalHtml, 0,
					countMathTokensWithClass(originalHtml, "del") + countMathTokensWithClass(originalHtml, "ins"));
		}
	}

	@Test
	public void outerAndInnerRevisionsDoNotDoubleMarkInHtml() throws Exception {
		for (int flag : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String markup = html(paragraphPackage(OUTER_AND_INNER_XML), flag, TextView.MARKUP);
			String text = visibleText(markup);
			assertTrue("both formulas drawn: " + text, text.contains("BOTHDEL") && text.contains("BOTHINS"));
			assertEquals("a deletion wins over an insertion inside or outside: " + markup,
					14, countMathTokensWithClass(markup, "del"));
			assertEquals("no insertion class where deletion wins: " + markup,
					0, countMathTokensWithClass(markup, "ins"));
			assertNoFoMathMarks(markup);
			assertMathCssRules(markup);

			String accepted = html(paragraphPackage(OUTER_AND_INNER_VIEWS_XML), flag, TextView.ACCEPTED);
			String acceptedText = visibleText(accepted);
			assertTrue("accepted keeps the insertion outside the deletion: " + acceptedText,
					acceptedText.contains("INSKEPT"));
			assertFalse("accepted hides the deletion and everything inside it: " + acceptedText,
					acceptedText.contains("DELKEPT") || acceptedText.contains("DELINNERINS"));
			assertFalse("accepted hides the deletion inside an insertion: " + acceptedText,
					acceptedText.contains("INSINNERDEL"));
			assertNoFoMathMarks(accepted);
			assertEquals("accepted result has no token class: " + accepted, 0,
					countMathTokensWithClass(accepted, "del") + countMathTokensWithClass(accepted, "ins"));

			String original = html(paragraphPackage(OUTER_AND_INNER_VIEWS_XML), flag, TextView.ORIGINAL);
			String originalText = visibleText(original);
			assertTrue("original keeps the deletion outside the insertion: " + originalText,
					originalText.contains("DELKEPT"));
			assertFalse("original hides the insertion and everything inside it: " + originalText,
					originalText.contains("INSKEPT") || originalText.contains("INSINNERDEL"));
			assertFalse("original hides the insertion inside a deletion: " + originalText,
					originalText.contains("DELINNERINS"));
			assertNoFoMathMarks(original);
			assertEquals("original result has no token class: " + original, 0,
					countMathTokensWithClass(original, "del") + countMathTokensWithClass(original, "ins"));
		}
	}

	private static final String OUTER_AROUND_SDT_XML =
			"<w:p " + NS + ">"
			+ "<w:del w:id=\"13\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+   "<w:sdt><w:sdtPr><w:alias w:val=\"D\"/></w:sdtPr><w:sdtContent>"
			+     "<m:oMath><m:r><m:t>SDTDEL</m:t></m:r></m:oMath>"
			+   "</w:sdtContent></w:sdt>"
			+ "</w:del>"
			+ "<w:ins w:id=\"14\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+   "<w:sdt><w:sdtPr><w:alias w:val=\"I\"/></w:sdtPr><w:sdtContent>"
			+     "<m:oMath><m:r><m:t>SDTINS</m:t></m:r></m:oMath>"
			+   "</w:sdtContent></w:sdt>"
			+ "</w:ins>"
			+ "</w:p>";

	/** A formula in a run-level sdt inside an outer revision is marked as the direct child is (visitor and XSLT). */
	@Test
	public void outerRevisionAroundContentControlInHtml() throws Exception {
		for (int flag : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String markup = html(paragraphPackage(OUTER_AROUND_SDT_XML), flag, TextView.MARKUP);
			String text = visibleText(markup);
			assertTrue("deleted formula drawn: " + text, text.contains("SDTDEL"));
			assertTrue("inserted formula drawn: " + text, text.contains("SDTINS"));
			assertEquals("deleted formula tokens marked .del: " + markup,
					6, countMathTokensWithClass(markup, "del"));
			assertEquals("inserted formula tokens marked .ins: " + markup,
					6, countMathTokensWithClass(markup, "ins"));
			assertNoFoMathMarks(markup);
			assertMathCssRules(markup);

			String accepted = html(paragraphPackage(OUTER_AROUND_SDT_XML), flag, TextView.ACCEPTED);
			String acceptedText = visibleText(accepted);
			assertTrue("accepted keeps the inserted formula: " + acceptedText, acceptedText.contains("SDTINS"));
			assertFalse("accepted hides the deleted formula: " + acceptedText, acceptedText.contains("SDTDEL"));
			assertNoFoMathMarks(accepted);
			assertEquals("accepted equation has no token class: " + accepted, 0,
					countMathTokensWithClass(accepted, "del") + countMathTokensWithClass(accepted, "ins"));

			String original = html(paragraphPackage(OUTER_AROUND_SDT_XML), flag, TextView.ORIGINAL);
			String originalText = visibleText(original);
			assertTrue("original keeps the deleted formula: " + originalText, originalText.contains("SDTDEL"));
			assertFalse("original hides the inserted formula: " + originalText, originalText.contains("SDTINS"));
			assertNoFoMathMarks(original);
			assertEquals("original equation has no token class: " + original, 0,
					countMathTokensWithClass(original, "del") + countMathTokensWithClass(original, "ins"));
		}
	}

	private static final String REAL_MUNDER_XML =
			"<m:oMath " + NS + ">"
			+ "<m:limLow><m:e><m:r><m:t>x</m:t></m:r></m:e>"
			+   "<m:lim><m:r><m:t>i</m:t></m:r></m:lim></m:limLow>"
			+ "<m:bar><m:barPr><m:pos m:val=\"bot\"/></m:barPr>"
			+   "<m:e><m:r><m:t>y</m:t></m:r></m:e></m:bar>"
			+ "<m:groupChr><m:e><m:r><m:t>z</m:t></m:r></m:e></m:groupChr>"
			+ "</m:oMath>";

	/** The underline change leaves real munder constructs (limits, low bar, low brace) as munder. */
	@Test
	public void realMunderConstructsAreUnchanged() throws Exception {
		CTOMath oMath = (CTOMath) XmlUtils.unwrap(
				XmlUtils.unmarshalString(REAL_MUNDER_XML, Context.jc, CTOMath.class));
		String mathML = new OmmlToMathML().toMathMLString(oMath);
		assertEquals("limLow, low bar and low groupChr each stay an munder: " + mathML,
				3, count(mathML, "<munder"));
		assertFalse("no insertion enclosure: " + mathML, mathML.contains("notation=\"bottom\""));
		assertTrue("the low bar keeps its own line: " + mathML,
				visibleText(mathML).contains("_"));
	}

	/** An inserted run is drawn in the insertion colour alone, with no underline and no underscore character. */
	@Test
	public void insertedMathUnderlineHasNoUnderscoreCharacter() throws Exception {
		String mathML = new OmmlToMathML(TextView.MARKUP).toMathMLString(unmarshal());
		assertTrue("inserted run drawn in the insertion colour: " + mathML,
				mathML.contains("mathcolor=\"#0000FF\""));
		assertFalse("inserted run has no underline: " + mathML,
				mathML.contains("notation=\"bottom\""));
		assertFalse("insertion mark is not an munder: " + mathML, mathML.contains("<munder"));
		assertFalse("no underscore character from an underline: " + mathML,
				mathML.contains(">_<"));
		assertFalse("MathML text has no stray underscore: " + visibleText(mathML),
				visibleText(mathML).contains("_"));
	}

	private static final String CTRLPR_DELETED_FRACTION_XML =
			"<m:oMath " + NS + ">"
			+ "<m:f><m:fPr><m:ctrlPr>"
			+   "<w:del w:id=\"21\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\"><w:rPr/></w:del>"
			+ "</m:ctrlPr></m:fPr>"
			+ "<m:num><m:r><m:t>1</m:t></m:r></m:num>"
			+ "<m:den><m:r><m:t>2</m:t></m:r></m:den>"
			+ "</m:f>"
			+ "</m:oMath>";

	/**
	 * A deleted fraction ctrlPr marks only the bar, by its colour: a strike along the bar is the bar
	 * itself, and one around the fraction would cross a numerator and denominator Word leaves black
	 * and unstruck (round mathrev-w1, W11).  In HTML the bar takes the .del-sym class, whose rule
	 * resets the arguments.
	 */
	@Test
	public void deletedFractionCtrlPrMarksOnlyTheBar() throws Exception {
		CTOMath oMath = (CTOMath) XmlUtils.unwrap(
				XmlUtils.unmarshalString(CTRLPR_DELETED_FRACTION_XML, Context.jc, CTOMath.class));
		String mathML = new OmmlToMathML(TextView.MARKUP).toMathMLString(oMath);
		assertEquals("nothing is struck: " + mathML, 0, count(mathML, "menclose"));
		Document doc = parse(mathML);
		Element mfrac = (Element) doc.getElementsByTagNameNS(MML_NS, "mfrac").item(0);
		assertEquals("the bar is red: " + mathML, "#FF0000", mfrac.getAttribute("mathcolor"));
		for (int i = 0; i < mfrac.getChildNodes().getLength(); i++) {
			Element arg = (Element) mfrac.getChildNodes().item(i);
			assertEquals("numerator/denominator stay black: " + mathML,
					"#000000", arg.getAttribute("mathcolor"));
		}

		String html = new OmmlToMathML(TextView.MARKUP).setHtml(true).toMathMLString(oMath);
		assertTrue("the bar's class: " + html, html.contains("<mfrac class=\"del-sym\">"));
		assertEquals("its arguments carry no class: " + html, 1, count(html, "class="));
		assertFalse("no MathML marks in HTML: " + html, html.contains("mathcolor") || html.contains("menclose"));
	}

	/**
	 * Word's form for inserted math another author deleted, {@code <m:r><w:ins><w:del>}: read by its
	 * own kind, not as the insertion around it.  Hidden in both the accepted view (deleted) and the
	 * original (inserted); in markup struck in the deleter's colour, as Word draws it (round
	 * mathrev-w1, O5 re-saved).
	 */
	@Test
	public void deletionInsideAnInsertionIsTheDeletion() throws Exception {
		CTOMath oMath = (CTOMath) XmlUtils.unwrap(XmlUtils.unmarshalString("<m:oMath " + NS + ">"
				+ "<m:r><m:t>x=</m:t></m:r>"
				+ "<m:r><w:ins w:id=\"31\" w:author=\"B\" w:date=\"2026-01-01T00:00:00Z\">"
				+   "<w:del w:id=\"32\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\"><m:t>y</m:t></w:del>"
				+ "</w:ins></m:r>"
				+ "<m:r><m:t>+1</m:t></m:r></m:oMath>", Context.jc, CTOMath.class));
		assertEquals("x=+1", visibleText(new OmmlToMathML(TextView.ACCEPTED).toMathMLString(oMath)));
		assertEquals("x=+1", visibleText(new OmmlToMathML(TextView.ORIGINAL).toMathMLString(oMath)));

		String mathML = new OmmlToMathML(TextView.MARKUP).toMathMLString(oMath);
		assertEquals("x=y+1", visibleText(mathML));
		Document doc = parse(mathML);
		NodeList encloses = doc.getElementsByTagNameNS(MML_NS, "menclose");
		assertEquals("y struck: " + mathML, 1, encloses.getLength());
		Element strike = (Element) encloses.item(0);
		assertEquals("horizontalstrike", strike.getAttribute("notation"));
		assertEquals("in the deletion colour: " + mathML, "#FF0000", strike.getAttribute("mathcolor"));
		assertEquals("y", strike.getTextContent().trim());
		assertTrue("not drawn as an insertion: " + mathML, coloured(doc, "#0000FF") == null);

		AuthorInks authors = AuthorInks.of(Arrays.asList("B", "A"), null, false);
		String byAuthor = new OmmlToMathML(TextView.MARKUP, authors).toMathMLString(oMath);
		assertTrue("in the deleter's ink: " + byAuthor,
				byAuthor.contains("mathcolor=\"#" + authors.hex("A") + "\""));
		assertFalse("not the inserter's: " + byAuthor, byAuthor.contains("#" + authors.hex("B")));

		String html = new OmmlToMathML(TextView.MARKUP).setHtml(true).toMathMLString(oMath);
		assertTrue("y's class is del in HTML: " + html, html.contains("<mi class=\"del\">y</mi>"));
		assertFalse("and not ins: " + html, html.contains("class=\"ins\""));
	}

	/** A run's m:rPr, which Word writes outside its wrapper, holds for the wrapper's text in markup too. */
	@Test
	public void runPropertiesOutsideTheWrapperHold() throws Exception {
		CTOMath oMath = (CTOMath) XmlUtils.unwrap(XmlUtils.unmarshalString("<m:oMath " + NS + ">"
				+ "<m:r><m:rPr><m:nor/></m:rPr><w:ins w:id=\"33\" w:author=\"B\" w:date=\"2026-01-01T00:00:00Z\">"
				+   "<m:t>if</m:t></w:ins></m:r></m:oMath>", Context.jc, CTOMath.class));
		for (TextView view : new TextView[] { TextView.MARKUP, TextView.ACCEPTED }) {
			String mathML = new OmmlToMathML(view).toMathMLString(oMath);
			assertTrue(view + ": normal text is an mtext: " + mathML, mathML.contains(">if</mtext>"));
		}
	}

	/**
	 * The FO colour property (and FOSettings) gives the FO converter author inks; the HTML
	 * routes leave revision colours to the stylesheet.
	 */
	@Test
	public void htmlRoutesIgnoreFoRevisionColourPropertyWhileFoUsesIt() throws Exception {
		String key = "docx4j.convert.out.fo.revisions.colour";
		String previous = org.docx4j.Docx4jProperties.getProperty(key);
		org.docx4j.Docx4jProperties.setProperty(key, "byAuthor");
		try {
			WordprocessingMLPackage pkg = paragraphPackage(OUTER_XML);
			String authorInk = "#" + AuthorInks.of(pkg).hex("A");

			HTMLSettings htmlSettings = new HTMLSettings();
			htmlSettings.setOpcPackage(pkg);
			String htmlSettingsMath = new OmmlToMathML().configure(htmlSettings, pkg)
					.toMathMLString(unmarshalStructures());
			assertFalse("HTML settings do not take the FO author ink: " + htmlSettingsMath,
					htmlSettingsMath.contains(authorInk));
			assertTrue("HTML settings keep the fixed colours: " + htmlSettingsMath,
					htmlSettingsMath.contains("mathcolor=\"#FF0000\"")
					&& htmlSettingsMath.contains("mathcolor=\"#0000FF\""));

			org.docx4j.convert.out.FOSettings foSettings = org.docx4j.Docx4J.createFOSettings();
			foSettings.setWmlPackage(pkg);
			String foMath = new OmmlToMathML().configure(foSettings, pkg)
					.toMathMLString(unmarshalStructures());
			assertTrue("FO settings take the author's ink from the FO property: " + foMath,
					foMath.contains("mathcolor=\"" + authorInk + "\"")
					&& !foMath.contains("mathcolor=\"#FF0000\""));

			for (int flag : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
				String html = html(paragraphPackage(OUTER_XML), flag, TextView.MARKUP);
				assertNoFoMathMarks(html);
				assertFalse("HTML does not draw the author's ink: " + html, html.contains(authorInk));
				assertEquals("deleted formula tokens marked .del: " + html,
						9, countMathTokensWithClass(html, "del"));
				assertEquals("inserted formula tokens marked .ins: " + html,
						9, countMathTokensWithClass(html, "ins"));
			}
		} finally {
			if (previous == null) {
				org.docx4j.Docx4jProperties.getProperties().remove(key);
			} else {
				org.docx4j.Docx4jProperties.setProperty(key, previous);
			}
		}
	}

	/** The Word-produced sample survives a full load -> save -> reload. */
	@Test
	public void sampleDocxRoundTrips() throws Exception {
		WordprocessingMLPackage pkg;
		try (InputStream is = ResourceUtils.getResource("tracked-changes-equations.docx")) {
			pkg = WordprocessingMLPackage.load(is);
		}
		String before = XmlUtils.marshaltoString(
				pkg.getMainDocumentPart().getJaxbElement(), true, Context.jc);
		assertTrue("tracked equation content missing after load",
				before.contains("<w:del ") && before.contains("<w:ins "));

		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		pkg.save(baos);
		WordprocessingMLPackage reloaded = WordprocessingMLPackage.load(
				new ByteArrayInputStream(baos.toByteArray()));
		String after = XmlUtils.marshaltoString(
				reloaded.getMainDocumentPart().getJaxbElement(), true, Context.jc);
		assertTrue("w:ins in equation lost on round trip", after.contains("<w:ins "));
		assertTrue("w:del in equation lost on round trip", after.contains("<w:del "));
		// specific deleted content from the sample survives
		assertTrue("deleted m:t content lost on round trip", after.contains("s^{-1}"));
	}

}
