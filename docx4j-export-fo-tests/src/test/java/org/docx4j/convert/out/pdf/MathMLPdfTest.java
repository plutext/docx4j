package org.docx4j.convert.out.pdf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.geom.Point2D;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.graphics.image.PDImage;
import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.fo.FOConversionContext;
import org.docx4j.convert.out.fo.XsltFOFunctions;
import org.docx4j.jaxb.Context;
import org.docx4j.math.CTOMath;
import org.docx4j.model.revisions.AuthorInks;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.P;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.junit.Test;

/**
 * PDF (XSL-FO) math: equations are emitted as MathML in
 * fo:instream-foreign-object, which the jeuclid-fop plugin renders. See
 * CR-008-math-pdf-fo. jeuclid is a dependency of docx4j-export-fo, so it is on the
 * test classpath here.
 */
public class MathMLPdfTest {

	private WordprocessingMLPackage load() throws Exception {
		String path = System.getProperty("user.dir")
				+ "/src/test/resources/math/equation-sample.docx";
		return WordprocessingMLPackage.load(new File(path));
	}

	private String toFO(int flag) throws Exception {
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(load());
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flag);
		return new String(baos.toByteArray(), StandardCharsets.UTF_8);
	}

	private void assertForeignObjectMathML(int flag) throws Exception {
		String fo = toFO(flag);
		assertTrue("FO should wrap the equation in fo:instream-foreign-object:\n" + fo,
				fo.contains("instream-foreign-object"));
		assertTrue("the equation should be MathML (<math>) inside the foreign object",
				fo.contains("http://www.w3.org/1998/Math/MathML"));
		assertTrue("the fraction should be an <mfrac>", fo.contains("<mfrac>"));
	}

	@Test
	public void visitorPathwayEmitsMathMLForeignObject() throws Exception {
		assertForeignObjectMathML(Docx4J.FLAG_EXPORT_PREFER_NONXSL);
	}

	@Test
	public void xsltPathwayEmitsMathMLForeignObject() throws Exception {
		assertForeignObjectMathML(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void rendersToPdfWithTheEquation() throws Exception {
		// jeuclid-fop is on the classpath, so the equation renders as vector paths;
		// the PDF is meaningfully larger than the text-only baseline (~12 KB).
		ByteArrayOutputStream os = new ByteArrayOutputStream();
		Docx4J.toPDF(load(), os);
		assertTrue("a PDF should be produced", os.size() > 3000);
		assertTrue("the PDF should carry the rendered equation (not just text): " + os.size()
				+ " bytes", os.size() > 13000);
	}

	private static final String NS =
			"xmlns:m=\"http://schemas.openxmlformats.org/officeDocument/2006/math\" "
			+ "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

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

	private WordprocessingMLPackage reproduction() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getContent().add(
				(org.docx4j.wml.P) org.docx4j.XmlUtils.unmarshalString(REPRO_P_XML,
						org.docx4j.jaxb.Context.jc, org.docx4j.wml.P.class));
		return pkg;
	}

	private String fo(WordprocessingMLPackage pkg, int flag, String colour,
			org.docx4j.model.text.TextView view) throws Exception {
		FOSettings settings = Docx4J.createFOSettings();
		settings.setWmlPackage(pkg);
		settings.setRevisionColour(colour);
		if (view != null) settings.setView(view);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(settings, baos, flag);
		return new String(baos.toByteArray(), StandardCharsets.UTF_8);
	}

	private static String text(String fo) {
		return fo.replaceAll("<[^>]*>", "").replaceAll("\\s", "");
	}

	/** Renders the FO's MathML with JEuclid (as jeuclid-fop does), returning the SVG. */
	private static String jeuclidSvg(String fo) throws Exception {
		return jeuclidSvg(fo, null);
	}

	/** Renders the MathML equation containing {@code requiredText} (or the first), as JEuclid SVG. */
	private static String jeuclidSvg(String fo, String requiredText) throws Exception {
		javax.xml.parsers.DocumentBuilderFactory dbf = javax.xml.parsers.DocumentBuilderFactory.newInstance();
		dbf.setNamespaceAware(true);
		org.w3c.dom.Document doc = dbf.newDocumentBuilder().parse(
				new ByteArrayInputStream(fo.getBytes(StandardCharsets.UTF_8)));
		org.w3c.dom.NodeList maths = doc.getElementsByTagNameNS(
				"http://www.w3.org/1998/Math/MathML", "math");
		org.w3c.dom.Element math = null;
		for (int i = 0; i < maths.getLength() && math == null; i++) {
			org.w3c.dom.Element m = (org.w3c.dom.Element) maths.item(i);
			if (requiredText == null || m.getTextContent().contains(requiredText)) {
				math = m;
			}
		}
		assertTrue("the FO carries the equation's MathML"
				+ (requiredText == null ? "" : " containing " + requiredText), math != null);
		return renderSvg(math);
	}

	/** Renders one MathML element with JEuclid (as jeuclid-fop does), returning the SVG. */
	private static String renderSvg(org.w3c.dom.Element math) throws Exception {
		ByteArrayOutputStream svg = new ByteArrayOutputStream();
		net.sourceforge.jeuclid.converter.Converter.getInstance().convert(math, svg,
				net.sourceforge.jeuclid.converter.Converter.TYPE_SVG,
				net.sourceforge.jeuclid.context.LayoutContextImpl.getDefaultLayoutContext());
		return svg.toString("UTF-8");
	}

	/** Renders a bare MathML menclose with {@code notation} and a red mathcolor through JEuclid. */
	private static String jeuclidMencloseSvg(String notation) throws Exception {
		String mathMl = "<math xmlns=\"http://www.w3.org/1998/Math/MathML\">"
				+ "<menclose notation=\"" + notation + "\" mathcolor=\"red\">"
				+ "<mi>a</mi><mo>+</mo><mi>b</mi></menclose></math>";
		javax.xml.parsers.DocumentBuilderFactory dbf = javax.xml.parsers.DocumentBuilderFactory.newInstance();
		dbf.setNamespaceAware(true);
		org.w3c.dom.Document doc = dbf.newDocumentBuilder().parse(
				new ByteArrayInputStream(mathMl.getBytes(StandardCharsets.UTF_8)));
		return renderSvg(doc.getDocumentElement());
	}

	/** The SVG's {@code <line>} elements. */
	private static List<org.w3c.dom.Element> svgLines(String svgText) throws Exception {
		javax.xml.parsers.DocumentBuilderFactory dbf = javax.xml.parsers.DocumentBuilderFactory.newInstance();
		dbf.setNamespaceAware(true);
		org.w3c.dom.Document svg = dbf.newDocumentBuilder().parse(
				new ByteArrayInputStream(svgText.getBytes(StandardCharsets.UTF_8)));
		org.w3c.dom.NodeList lines = svg.getElementsByTagNameNS("http://www.w3.org/2000/svg", "line");
		List<org.w3c.dom.Element> result = new ArrayList<org.w3c.dom.Element>();
		for (int i = 0; i < lines.getLength(); i++) {
			result.add((org.w3c.dom.Element) lines.item(i));
		}
		return result;
	}

	private static boolean isDiagonal(org.w3c.dom.Element line) {
		return !line.getAttribute("x1").equals(line.getAttribute("x2"))
				&& !line.getAttribute("y1").equals(line.getAttribute("y2"));
	}

	/**
	 * JEuclid 3.1.14's Menclose implements only radical, longdiv, updiagonalstrike,
	 * downdiagonalstrike and actuarial.  Recorded by rendering each notation directly:
	 * horizontalstrike and bottom are ignored (the content is drawn plain, with no line),
	 * updiagonalstrike draws one rising diagonal, downdiagonalstrike one falling diagonal, and
	 * both together draw two diagonals (the fallback addJEUclidNotations uses for a deletion).
	 */
	@Test
	public void jeuclid314MencloseNotationRenderingIsRecorded() throws Exception {
		String horizontalStrike = jeuclidMencloseSvg("horizontalstrike");
		assertEquals("JEuclid 3.1.14 ignores horizontalstrike (lays content out plain):\n"
				+ horizontalStrike, 0, svgLines(horizontalStrike).size());
		String bottom = jeuclidMencloseSvg("bottom");
		assertEquals("JEuclid 3.1.14 ignores bottom (lays content out plain):\n" + bottom,
				0, svgLines(bottom).size());

		List<org.w3c.dom.Element> up = svgLines(jeuclidMencloseSvg("updiagonalstrike"));
		assertEquals("JEuclid 3.1.14 draws updiagonalstrike as one line", 1, up.size());
		assertTrue("updiagonalstrike is a diagonal line", isDiagonal(up.get(0)));
		List<org.w3c.dom.Element> down = svgLines(jeuclidMencloseSvg("downdiagonalstrike"));
		assertEquals("JEuclid 3.1.14 draws downdiagonalstrike as one line", 1, down.size());
		assertTrue("downdiagonalstrike is a diagonal line", isDiagonal(down.get(0)));
		List<org.w3c.dom.Element> both = svgLines(
				jeuclidMencloseSvg("updiagonalstrike downdiagonalstrike"));
		assertEquals("JEuclid 3.1.14 draws both diagonals as the two-line fallback", 2, both.size());
		assertTrue("both fallback lines are diagonal",
				isDiagonal(both.get(0)) && isDiagonal(both.get(1)));
	}

	/** Renders the FO's MathML with JEuclid (as jeuclid-fop does) and checks the strike is drawn in red. */
	private static void assertJEuclidDrawsTheStrike(String fo) throws Exception {
		assertJEuclidDrawsTheStrike(fo, 1);
	}

	/** As {@link #assertJEuclidDrawsTheStrike(String)}, for {@code strikes} horizontalstrike marks. */
	private static void assertJEuclidDrawsTheStrike(String fo, int strikes) throws Exception {
		assertTrue("the FO keeps horizontalstrike and adds JEuclid's two diagonals inside it: " + fo,
				fo.contains("notation=\"horizontalstrike\"")
				&& fo.contains("notation=\"updiagonalstrike downdiagonalstrike\""));
		String svgText = jeuclidSvg(fo);
		int diagonals = 0;
		for (org.w3c.dom.Element line : svgLines(svgText)) {
			if (isDiagonal(line)) diagonals++;
		}
		assertEquals("JEuclid draws each deleted strike as its two fallback diagonals:\n"
				+ svgText, 2 * strikes, diagonals);
		assertTrue("the strike is in red: " + svgText, svgText.contains("stroke=\"red\""));
	}

	/** JEuclid draws inserted math in the insertion colour alone, with no underline line. */
	private static void assertJEuclidDrawsColourOnly(String fo, String equationText, String hex)
			throws Exception {
		String svgText = jeuclidSvg(fo, equationText);
		String lower = svgText.toLowerCase(java.util.Locale.ROOT);
		assertTrue("JEuclid draws the inserted formula in " + hex + ":\n" + svgText,
				lower.contains(hex.replace("#", "").toLowerCase(java.util.Locale.ROOT))
				|| ("#0000FF".equals(hex) && lower.contains("blue")));
		assertTrue("JEuclid draws no underline line for the inserted formula:\n" + svgText,
				svgLines(svgText).isEmpty());
	}

	/**
	 * With byAuthor, the conversion's AuthorInks are scanned once and shared by every equation's converter;
	 * adding an earlier author to the package afterwards must not rescan for the next formula.
	 */
	@Test
	public void byAuthorAuthorInksAreScannedOncePerConversionAndSharedByMathConverters()
			throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getContent().add((P) XmlUtils.unmarshalString(
				"<w:p " + NS + "><w:ins w:id=\"1\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
						+ "<w:r><w:t>A</w:t></w:r></w:ins></w:p>",
				Context.jc, P.class));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setWmlPackage(pkg);
		settings.setRevisionColour("byAuthor");
		FOConversionContext context = new FOConversionContext(settings, pkg, null);

		CTOMath math = (CTOMath) XmlUtils.unwrap(XmlUtils.unmarshalString(
				"<m:oMath " + NS + "><m:r>"
						+ "<w:del w:id=\"2\" w:author=\"B\" w:date=\"2026-01-01T00:00:00Z\">"
						+ "<w:rPr/><m:t>x</m:t></w:del></m:r></m:oMath>",
				Context.jc, CTOMath.class));
		// The first formula scans the package: A takes the first ink, the unseen B the second.
		assertEquals("#0078D4", mathColor(XsltFOFunctions.mathToFO(context, math)));

		AuthorInks inks = context.getAuthorInks();
		assertNotNull("byAuthor has author inks", inks);
		assertSame("the context keeps one AuthorInks instance", inks, context.getAuthorInks());

		// Add a revision by B before A: a fresh scan would now give B the first ink (D13438).
		pkg.getMainDocumentPart().getContent().add(0, (P) XmlUtils.unmarshalString(
				"<w:p " + NS + "><w:ins w:id=\"3\" w:author=\"B\" w:date=\"2026-01-01T00:00:00Z\">"
						+ "<w:r><w:t>B</w:t></w:r></w:ins></w:p>",
				Context.jc, P.class));
		assertSame("the context still has the one AuthorInks instance", inks, context.getAuthorInks());
		assertEquals("the next formula shares the cached inks, not a fresh scan",
				"#0078D4", mathColor(XsltFOFunctions.mathToFO(context, math)));

		FOSettings fixedSettings = Docx4J.createFOSettings();
		fixedSettings.setWmlPackage(pkg);
		FOConversionContext fixedContext = new FOConversionContext(fixedSettings, pkg, null);
		assertNull("fixed colours need no author inks", fixedContext.getAuthorInks());
		assertNull("fixed colours keep no author inks", fixedContext.getAuthorInks());
		assertEquals("#FF0000", mathColor(XsltFOFunctions.mathToFO(fixedContext, math)));
	}

	/** The first mathcolor attribute in the math element of an FO fragment, or null. */
	private static String mathColor(DocumentFragment frag) {
		Element ifo = (Element) frag.getFirstChild();
		Element math = (Element) ifo.getFirstChild();
		return firstMathColor(math);
	}

	private static String firstMathColor(Node node) {
		if (node instanceof Element && ((Element) node).hasAttribute("mathcolor")) {
			return ((Element) node).getAttribute("mathcolor");
		}
		for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
			String colour = firstMathColor(child);
			if (colour != null) return colour;
		}
		return null;
	}

	/** The upstream issue's reproduction paragraph, in FO and PDF, both routes, and the views. */
	@Test
	public void trackedDeletedMathIsDrawnInFoAndPdf() throws Exception {
		for (int flag : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String fo = fo(reproduction(), flag, null, null);
			String text = text(fo);
			assertTrue("deleted text drawn: " + text, text.contains("Case1:"));
			assertTrue("deleted formula drawn: " + text, text.contains("a+b"));
			assertTrue("deleted formula struck through: " + fo, fo.contains("horizontalstrike"));
			assertTrue("deleted formula in red: " + fo, fo.contains("mathcolor=\"#FF0000\""));
			assertJEuclidDrawsTheStrike(fo);

			String byAuthor = fo(reproduction(), flag, "byAuthor", null);
			assertTrue("deleted formula in author's ink: " + byAuthor,
					byAuthor.contains("mathcolor=\"#D13438\"") && !byAuthor.contains("mathcolor=\"#FF0000\""));

			String accepted = fo(reproduction(), flag, null, org.docx4j.model.text.TextView.ACCEPTED);
			assertTrue("accepted view omits the deleted text: " + text(accepted),
					!text(accepted).contains("Case1:") && !text(accepted).contains("a+b"));

			String original = fo(reproduction(), flag, null, org.docx4j.model.text.TextView.ORIGINAL);
			String originalText = text(original);
			assertTrue("original view keeps the deleted text and formula: " + originalText,
					originalText.contains("Case1:") && originalText.contains("a+b"));
			assertTrue("original view has no mark: " + original, !original.contains("horizontalstrike"));
		}
		ByteArrayOutputStream pdf = new ByteArrayOutputStream();
		Docx4J.toPDF(reproduction(), pdf);
		assertTrue("a PDF should be produced", pdf.size() > 3000);
	}

	/** One stroked segment from the PDF, with its stroke colour as #RRGGBB. */
	private static final class StruckSegment {
		final Point2D p0, p1;
		final String colour;

		StruckSegment(Point2D p0, Point2D p1, String colour) {
			this.p0 = p0;
			this.p1 = p1;
			this.colour = colour;
		}

		boolean isDiagonal() {
			return p0.getX() != p1.getX() && p0.getY() != p1.getY();
		}

		double slope() {
			return (p1.getY() - p0.getY()) / (p1.getX() - p0.getX());
		}

		@Override
		public String toString() {
			return colour + " " + p0 + " -> " + p1;
		}
	}

	/** All two-point stroked paths drawn on the PDF's first page. */
	private static List<StruckSegment> strokedSegments(byte[] pdf) throws Exception {
		final List<StruckSegment> segments = new ArrayList<StruckSegment>();
		try (PDDocument doc = Loader.loadPDF(pdf)) {
			PDPage page = doc.getPage(0);
			PDFGraphicsStreamEngine engine = new PDFGraphicsStreamEngine(page) {
				private final List<Point2D> path = new ArrayList<Point2D>();
				private Point2D current = new Point2D.Double();

				private void add(Point2D p) {
					path.add(p);
					current = p;
				}

				@Override
				public void appendRectangle(Point2D p0, Point2D p1, Point2D p2, Point2D p3) {
					add(p0); add(p1); add(p2); add(p3);
				}

				@Override
				public void moveTo(float x, float y) {
					add(new Point2D.Float(x, y));
				}

				@Override
				public void lineTo(float x, float y) {
					add(new Point2D.Float(x, y));
				}

				@Override
				public void curveTo(float x1, float y1, float x2, float y2, float x3, float y3) {
					add(new Point2D.Float(x3, y3));
				}

				@Override
				public Point2D getCurrentPoint() {
					return current;
				}

				@Override
				public void closePath() {
				}

				@Override
				public void endPath() {
					path.clear();
				}

				@Override
				public void strokePath() throws IOException {
					if (path.size() == 2) {
						int rgb = getGraphicsState().getStrokingColor().toRGB();
						segments.add(new StruckSegment(path.get(0), path.get(1),
								String.format("#%06X", rgb & 0xFFFFFF)));
					}
					path.clear();
				}

				@Override
				public void fillPath(int windingRule) {
					path.clear();
				}

				@Override
				public void fillAndStrokePath(int windingRule) {
					fillPath(windingRule);
				}

				@Override
				public void clip(int windingRule) {
				}

				@Override
				public void shadingFill(COSName shadingName) {
				}

				@Override
				public void drawImage(PDImage pdImage) {
				}
			};
			engine.processPage(page);
		}
		return segments;
	}

	/**
	 * The PDF's deleted-formula strike is the chosen fallback: two red diagonal strokes (the X);
	 * JEuclid 3.1.14 cannot draw a horizontal strike.
	 */
	@Test
	public void deletedMathStrikeInPdfIsTheTwoDiagonalFallbackLines() throws Exception {
		ByteArrayOutputStream pdf = new ByteArrayOutputStream();
		Docx4J.toPDF(reproduction(), pdf);
		List<StruckSegment> redDiagonals = new ArrayList<StruckSegment>();
		for (StruckSegment segment : strokedSegments(pdf.toByteArray())) {
			if ("#FF0000".equals(segment.colour) && segment.isDiagonal()) {
				redDiagonals.add(segment);
			}
		}
		assertEquals("the deleted formula is struck by two red diagonal strokes: " + redDiagonals,
				2, redDiagonals.size());
		assertTrue("the two strokes cross (opposite slopes), not a horizontal line: " + redDiagonals,
				redDiagonals.get(0).slope() * redDiagonals.get(1).slope() < 0);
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

	private static final String CTRLPR_DELETED_FRACTION_XML =
			"<w:p " + NS + ">"
			+ "<m:oMath><m:f><m:fPr><m:ctrlPr>"
			+   "<w:del w:id=\"20\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\"><w:rPr/></w:del>"
			+ "</m:ctrlPr></m:fPr>"
			+   "<m:num><m:r><m:t>1</m:t></m:r></m:num>"
			+   "<m:den><m:r><m:t>2</m:t></m:r></m:den>"
			+ "</m:f></m:oMath>"
			+ "</w:p>";

	/**
	 * A deleted fraction ctrlPr: only the bar is red, numerator/denominator black and unstruck.  The bar
	 * is not struck: a strike along it is the bar itself, and JEuclid's diagonal fallback around the
	 * fraction would cross the numerator and denominator (round mathrev-w1, W11).
	 */
	@Test
	public void deletedFractionCtrlPrMarksOnlyTheBarInFoAndPdf() throws Exception {
		for (int flag : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String fo = fo(paragraphPackage(CTRLPR_DELETED_FRACTION_XML), flag, null, null);
			assertEquals("nothing is struck: " + fo, 0, count(fo, "horizontalstrike"));
			assertEquals("the bar is red: " + fo,
					1, count(fo, "mathcolor=\"#FF0000\""));
			assertEquals("numerator and denominator stay black: " + fo,
					2, count(fo, "mathcolor=\"#000000\""));
			assertFalse("no insertion underline: " + fo, fo.contains("notation=\"bottom\""));
			String svg = jeuclidSvg(fo);
			assertTrue("JEuclid draws the bar in red: " + svg, svg.contains("stroke=\"red\""));
			for (org.w3c.dom.Element line : svgLines(svg)) {
				assertFalse("no diagonal strike: " + svg, isDiagonal(line));
			}
			assertTrue("the numerator and denominator are drawn: " + text(fo),
					text(fo).contains("1") && text(fo).contains("2"));
		}
		ByteArrayOutputStream pdf = new ByteArrayOutputStream();
		Docx4J.toPDF(paragraphPackage(CTRLPR_DELETED_FRACTION_XML), pdf);
		assertTrue("a PDF should be produced", pdf.size() > 3000);
	}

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
				(org.docx4j.wml.P) org.docx4j.XmlUtils.unmarshalString(pXml,
						org.docx4j.jaxb.Context.jc, org.docx4j.wml.P.class));
		return pkg;
	}

	private static int count(String s, String needle) {
		int n = 0, i = 0;
		while ((i = s.indexOf(needle, i)) >= 0) {
			n++;
			i += needle.length();
		}
		return n;
	}

	/** A whole equation in an outer w:del/w:ins, in FO and PDF, both routes, three views and byAuthor. */
	@Test
	public void outerRevisionsAreDrawnInFoAndPdf() throws Exception {
		for (int flag : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String fo = fo(paragraphPackage(OUTER_XML), flag, null, null);
			String text = text(fo);
			assertTrue("deleted formula drawn: " + text, text.contains("DELMATH"));
			assertTrue("inserted formula drawn: " + text, text.contains("INSMATH"));
			assertEquals("each deleted run struck (the fraction bar coloured): " + fo,
					4, count(fo, "horizontalstrike"));
			assertFalse("inserted formula has no underline: " + fo, fo.contains("notation=\"bottom\""));
			assertTrue("deleted formula in red: " + fo, fo.contains("mathcolor=\"#FF0000\""));
			assertTrue("inserted formula in blue: " + fo, fo.contains("mathcolor=\"#0000FF\""));
			assertFalse("insertion mark leaves no underscore in FO text: " + text,
					text.contains("_"));
			assertJEuclidDrawsTheStrike(fo, 4);

			String byAuthor = fo(paragraphPackage(OUTER_XML), flag, "byAuthor", null);
			assertTrue("both formulas in the author's ink: " + byAuthor,
					count(byAuthor, "mathcolor=\"#D13438\"") == 10
					&& !byAuthor.contains("mathcolor=\"#FF0000\"")
					&& !byAuthor.contains("mathcolor=\"#0000FF\""));

			String accepted = fo(paragraphPackage(OUTER_XML), flag, null, org.docx4j.model.text.TextView.ACCEPTED);
			String acceptedText = text(accepted);
			assertTrue("accepted keeps the inserted formula: " + acceptedText, acceptedText.contains("INSMATH"));
			assertFalse("accepted hides the deleted formula: " + acceptedText, acceptedText.contains("DELMATH"));
			assertFalse("accepted formula is plain: " + accepted,
					accepted.contains("horizontalstrike") || accepted.contains("mathcolor"));

			String original = fo(paragraphPackage(OUTER_XML), flag, null, org.docx4j.model.text.TextView.ORIGINAL);
			String originalText = text(original);
			assertTrue("original keeps the deleted formula: " + originalText, originalText.contains("DELMATH"));
			assertFalse("original hides the inserted formula: " + originalText, originalText.contains("INSMATH"));
			assertFalse("original formula is plain: " + original,
					original.contains("horizontalstrike") || original.contains("mathcolor"));
		}
		ByteArrayOutputStream pdf = new ByteArrayOutputStream();
		Docx4J.toPDF(paragraphPackage(OUTER_XML), pdf);
		assertTrue("a PDF should be produced", pdf.size() > 3000);
	}

	/** Moved math: unmarked with fixed colours; byAuthor Word's green, moved-away doubly struck, moved-here plain. */
	@Test
	public void outerMovesAreDrawnInFoAndPdf() throws Exception {
		for (int flag : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String fo = fo(paragraphPackage(OUTER_MOVES_XML), flag, null, null);
			String text = text(fo);
			assertTrue("moved-from formula drawn: " + text, text.contains("MOVEFROM"));
			assertTrue("moved-to formula drawn: " + text, text.contains("MOVETO"));
			assertFalse("moved math is unmarked with fixed colours: " + fo,
					fo.contains("horizontalstrike") || fo.contains("notation=\"bottom\"")
					|| fo.contains("mathcolor"));
			assertFalse("move mark leaves no underscore in FO text: " + text,
					text.contains("_"));

			String byAuthor = fo(paragraphPackage(OUTER_MOVES_XML), flag, "byAuthor", null);
			assertTrue("moved formulas in Word's move colour: " + byAuthor,
					count(byAuthor, "mathcolor=\"#2C6234\"") == 2
					&& !byAuthor.contains("mathcolor=\"#FF0000\"")
					&& !byAuthor.contains("mathcolor=\"#0000FF\""));
			assertEquals("moved-away formula doubly struck, moved-here not lined: " + byAuthor,
					2, count(byAuthor, "horizontalstrike"));
			assertFalse("moved-here formula has no underline: " + byAuthor,
					byAuthor.contains("notation=\"bottom\""));
			String moveSvg = jeuclidSvg(byAuthor);
			int moveDiagonals = 0;
			for (org.w3c.dom.Element line : svgLines(moveSvg)) {
				if (isDiagonal(line)) moveDiagonals++;
			}
			assertEquals("JEuclid draws the moved-away double strike as four diagonals:\n" + moveSvg,
					4, moveDiagonals);
			assertTrue("the moved-away strike is in Word's move colour: " + moveSvg,
					moveSvg.contains("rgb(44,98,52)"));

			String accepted = text(fo(paragraphPackage(OUTER_MOVES_XML), flag, null,
					org.docx4j.model.text.TextView.ACCEPTED));
			assertTrue("accepted keeps the moved-to formula: " + accepted, accepted.contains("MOVETO"));
			assertFalse("accepted hides the moved-from formula: " + accepted, accepted.contains("MOVEFROM"));

			String original = text(fo(paragraphPackage(OUTER_MOVES_XML), flag, null,
					org.docx4j.model.text.TextView.ORIGINAL));
			assertTrue("original keeps the moved-from formula: " + original, original.contains("MOVEFROM"));
			assertFalse("original hides the moved-to formula: " + original, original.contains("MOVETO"));
		}
		ByteArrayOutputStream pdf = new ByteArrayOutputStream();
		Docx4J.toPDF(paragraphPackage(OUTER_MOVES_XML), pdf);
		assertTrue("a PDF should be produced", pdf.size() > 3000);
	}

	private static final String INSERTED_P_XML =
			"<w:p " + NS + ">"
			+ "<m:oMath>"
			+   "<m:r><w:ins w:id=\"2\" w:author=\"A\" w:date=\"2026-01-01T00:00:00Z\">"
			+     "<w:rPr><w:rFonts w:ascii=\"Cambria Math\" w:hAnsi=\"Cambria Math\"/></w:rPr>"
			+     "<m:t>a+b</m:t>"
			+   "</w:ins></m:r>"
			+ "</m:oMath>"
			+ "</w:p>";

	/** Inserted math is the insertion colour alone, with no underline and no underscore text. */
	@Test
	public void insertedMathUnderlineIsContinuousAndHasNoUnderscoreText() throws Exception {
		for (int flag : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String fo = fo(paragraphPackage(INSERTED_P_XML), flag, null, null);
			assertTrue("inserted formula in the insertion colour: " + fo,
					fo.contains("mathcolor=\"#0000FF\""));
			assertFalse("inserted formula has no underline: " + fo, fo.contains("notation=\"bottom\""));
			assertFalse("inserted formula is not struck: " + fo, fo.contains("horizontalstrike"));
			assertFalse("no underscore character in MathML: " + fo, fo.contains(">_<"));
			assertFalse("no stray underscore in FO text: " + text(fo), text(fo).contains("_"));
			assertJEuclidDrawsColourOnly(fo, "a+b", "#0000FF");

			String byAuthor = fo(paragraphPackage(INSERTED_P_XML), flag, "byAuthor", null);
			assertTrue("inserted formula in author's ink: " + byAuthor,
					byAuthor.contains("mathcolor=\"#D13438\"")
					&& !byAuthor.contains("mathcolor=\"#0000FF\""));
			assertFalse("byAuthor inserted formula has no underline: " + byAuthor,
					byAuthor.contains("notation=\"bottom\""));
			assertFalse("no stray underscore in byAuthor FO text: " + text(byAuthor),
					text(byAuthor).contains("_"));

			String accepted = fo(paragraphPackage(INSERTED_P_XML), flag, null,
					org.docx4j.model.text.TextView.ACCEPTED);
			assertTrue("accepted keeps inserted formula: " + text(accepted),
					text(accepted).contains("a+b"));
			assertFalse("accepted formula is plain: " + accepted,
					accepted.contains("horizontalstrike") || accepted.contains("mathcolor"));

			String original = fo(paragraphPackage(INSERTED_P_XML), flag, null,
					org.docx4j.model.text.TextView.ORIGINAL);
			assertFalse("original hides inserted formula: " + text(original),
					text(original).contains("a+b"));
			assertFalse("original has no mark: " + original,
					original.contains("horizontalstrike") || original.contains("mathcolor"));
		}
		ByteArrayOutputStream pdf = new ByteArrayOutputStream();
		Docx4J.toPDF(paragraphPackage(INSERTED_P_XML), pdf);
		assertTrue("a PDF should be produced", pdf.size() > 3000);
		try (org.apache.pdfbox.pdmodel.PDDocument doc =
				org.apache.pdfbox.Loader.loadPDF(pdf.toByteArray())) {
			String extracted = new org.apache.pdfbox.text.PDFTextStripper().getText(doc);
			assertFalse("PDF extracted text has no stray underscore: " + extracted,
					extracted.contains("_"));
		}
	}

	@Test
	public void outerAndInnerRevisionsDoNotDoubleMarkInFoAndPdf() throws Exception {
		for (int flag : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String fo = fo(paragraphPackage(OUTER_AND_INNER_XML), flag, null, null);
			String text = text(fo);
			assertTrue("both formulas drawn: " + text, text.contains("BOTHDEL") && text.contains("BOTHINS"));
			assertEquals("a deletion wins over an insertion inside or outside: " + fo,
					2, count(fo, "horizontalstrike"));
			assertEquals("no insertion mark where deletion wins: " + fo, 0, count(fo, "notation=\"bottom\""));
			assertEquals("both in the deletion colour: " + fo,
					2, count(fo, "mathcolor=\"#FF0000\""));
			assertFalse("no insertion colour where deletion wins: " + fo,
					fo.contains("mathcolor=\"#0000FF\""));

			String accepted = fo(paragraphPackage(OUTER_AND_INNER_VIEWS_XML), flag, null,
					org.docx4j.model.text.TextView.ACCEPTED);
			String acceptedText = text(accepted);
			assertTrue("accepted keeps the insertion outside the deletion: " + acceptedText,
					acceptedText.contains("INSKEPT"));
			assertFalse("accepted hides the deletion and everything inside it: " + acceptedText,
					acceptedText.contains("DELKEPT") || acceptedText.contains("DELINNERINS"));
			assertFalse("accepted hides the deletion inside an insertion: " + acceptedText,
					acceptedText.contains("INSINNERDEL"));
			assertFalse("accepted result is plain: " + accepted,
					accepted.contains("horizontalstrike") || accepted.contains("mathcolor"));

			String original = fo(paragraphPackage(OUTER_AND_INNER_VIEWS_XML), flag, null,
					org.docx4j.model.text.TextView.ORIGINAL);
			String originalText = text(original);
			assertTrue("original keeps the deletion outside the insertion: " + originalText,
					originalText.contains("DELKEPT"));
			assertFalse("original hides the insertion and everything inside it: " + originalText,
					originalText.contains("INSKEPT") || originalText.contains("INSINNERDEL"));
			assertFalse("original hides the insertion inside a deletion: " + originalText,
					originalText.contains("DELINNERINS"));
			assertFalse("original result is plain: " + original,
					original.contains("horizontalstrike") || original.contains("mathcolor"));
		}
	}
}
