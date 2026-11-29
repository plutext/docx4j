/*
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

 */
package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.xml.parsers.DocumentBuilderFactory;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.ConversionHyperlinkHandler;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.ErrorHandling;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.OutputIncompleteException;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.junit.After;
import org.junit.Test;
import org.w3c.dom.Document;

/**
 * CR-089 phase 3 (D1): {@code docx4j.convert.out.errorHandling}, best-effort or strict, set per conversion on its
 * settings, and the report of what a conversion left out.  An element is made to fail by public API: a font mapper
 * that throws for one font once the conversion has started (the paragraph using it fails, in the walk), an image
 * handler that throws (its drawing fails), a hyperlink handler that throws (the link's writer fails).
 */
public class ErrorHandlingTest {

	private static final String FO = "http://www.w3.org/1999/XSL/Format";

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" "
			+ "xmlns:v=\"urn:schemas-microsoft-com:vml\" "
			+ "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"";

	/** The font a run names to fail its paragraph: the mapper throws for it, once armed */
	private static final String BOOM = "Boom Font";

	/** A font mapper that throws for {@link #BOOM} once armed: armed after the settings are made, which ask it too */
	private static final class FailingMapper extends org.docx4j.fonts.IdentityPlusMapper {
		boolean armed = false;
		FailingMapper() throws Exception {
			super();
		}
		@Override
		public org.docx4j.fonts.PhysicalFont get(String key) {
			if (armed && BOOM.equals(key)) throw new IllegalStateException("a font mapper that fails");
			return super.get(key);
		}
	}

	/** A handler for every link, which throws: the link's writer fails */
	private static final ConversionHyperlinkHandler THROWS = new ConversionHyperlinkHandler() {
		@Override
		public void handleHyperlink(Model model, OpcPackage pkg, Part part) throws Docx4JException {
			throw new IllegalStateException("a link handler that fails");
		}
	};

	@After
	public void unsetTheProperty() {
		Docx4jProperties.setProperty(ErrorHandling.PROPERTY, "");
		Docx4jProperties.setProperty("docx4j.Convert.Out.Lossy", "");
	}

	// ------------------------------------------------------------------ best-effort, the default

	/** Best-effort, the default: the paragraph that failed is written as nothing, the rest is, and the report says so */
	@Test
	public void bestEffortLeavesOutTheParagraphThatFailed() throws Exception {
		FailingMapper m = new FailingMapper();
		FOSettings s = settings(failingParagraphInTheMiddle(m), null);
		m.armed = true;
		String text = text(fo(s));
		assertTrue(text, text.contains("BEFORE the paragraph.") && text.contains("AFTER the paragraph."));
		assertFalse(text, text.contains("PARTLY") || text.contains("BOOM"));

		ConversionReport report = s.getReport();
		assertEquals(ErrorHandling.BEST_EFFORT, report.getErrorHandling());
		assertFalse(report.isComplete());
		List<ConversionReport.Entry> out = report.getLeftOut();
		assertEquals(out.toString(), 1, out.size());
		ConversionReport.Entry e = out.get(0);
		assertEquals(ConversionReport.ELEMENT_FAILED, e.getCode());
		assertTrue(e.getDetail(), e.getDetail().startsWith("a paragraph (w:p) in /word/document.xml: "));
		assertTrue(e.getDetail(), e.getDetail().contains("a font mapper that fails"));
		assertTrue(e.getCause() instanceof IllegalStateException);
		assertFalse(e.isFatal());
	}

	/** ... and the PDF is made */
	@Test
	public void bestEffortMakesThePdf() throws Exception {
		FailingMapper m = new FailingMapper();
		FOSettings s = settings(failingParagraphInTheMiddle(m), null);
		m.armed = true;
		assertPdf(pdf(s));
		assertEquals(1, s.getReport().getLeftOut().size());
	}

	/** A cell's only paragraph: the paragraph is left out, not its table; its cell stays, and FOP takes it */
	@Test
	public void aParagraphInACellIsLeftOutNotItsTable() throws Exception {
		FailingMapper m = new FailingMapper();
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "BEFORE the table.");
		mdp.getContent().add(el("<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"3000\"/><w:gridCol w:w=\"3000\"/></w:tblGrid>"
				+ "<w:tr>" + tc(FAILING_P) + tc("<w:p><w:r><w:t>THE OTHER CELL</w:t></w:r></w:p>") + "</w:tr>"
				+ "<w:tr>" + tc("<w:p><w:r><w:t>ROW 2a</w:t></w:r></w:p>") + tc("<w:p><w:r><w:t>ROW 2b</w:t></w:r></w:p>") + "</w:tr>"
				+ "</w:tbl>"));
		para(mdp, "AFTER the table.");
		p.setFontMapper(m);

		FOSettings s = settings(p, null);
		m.armed = true;
		Document fo = fo(s);
		assertEquals(4, fo.getElementsByTagNameNS(FO, "table-cell").getLength());
		String text = text(fo);
		assertTrue(text, text.contains("THE OTHER CELL") && text.contains("ROW 2b") && text.contains("AFTER the table."));
		assertFalse(text, text.contains("BOOM"));
		assertEquals(1, s.getReport().getLeftOut().size());

		m.armed = false;
		FOSettings pdf = settings(p, null);
		m.armed = true;
		assertPdf(pdf(pdf));
	}

	/** A header's only paragraph: left out, and FOP takes the header */
	@Test
	public void aHeadersOnlyParagraphIsLeftOut() throws Exception {
		FailingMapper m = new FailingMapper();
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "THE BODY.");
		org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart hp = new org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart();
		hp.setJaxbElement((org.docx4j.wml.Hdr) XmlUtils.unmarshalString("<w:hdr " + NS + ">" + FAILING_P + "</w:hdr>"));
		org.docx4j.relationships.Relationship rel = mdp.addTargetPart(hp);
		org.docx4j.wml.SectPr sectPr = p.getDocumentModel().getSections().get(0).getSectPr();
		org.docx4j.wml.HeaderReference ref = new org.docx4j.wml.HeaderReference();
		ref.setId(rel.getId());
		ref.setType(org.docx4j.wml.HdrFtrRef.DEFAULT);
		sectPr.getEGHdrFtrReferences().add(ref);
		p.setFontMapper(m);

		FOSettings s = settings(p, null);
		m.armed = true;
		String text = text(fo(s));
		assertTrue(text, text.contains("THE BODY."));
		assertFalse(text, text.contains("BOOM"));
		List<ConversionReport.Entry> out = s.getReport().getLeftOut();
		assertEquals(out.toString(), 1, out.size());
		assertTrue(out.get(0).getDetail(), out.get(0).getDetail().contains("/word/header"));

		m.armed = false;
		FOSettings pdf = settings(p, null);
		m.armed = true;
		assertPdf(pdf(pdf));
	}

	/** A drawing whose conversion fails: the drawing is left out, not its paragraph */
	@Test
	public void aDrawingIsLeftOutNotItsParagraph() throws Exception {
		FOSettings s = settings(withPicture(), null);
		s.setImageHandler((picture, relationship, part) -> {
			throw new IllegalStateException("an image handler that fails");
		});
		String text = text(fo(s));
		assertTrue(text, text.contains("TEXT BEFORE the picture") && text.contains("TEXT AFTER the picture"));
		List<ConversionReport.Entry> out = s.getReport().getLeftOut();
		assertEquals(out.toString(), 1, out.size());
		assertTrue(out.get(0).getDetail(), out.get(0).getDetail().startsWith("a drawing (w:drawing)"));
	}

	/** A writer that fails (a hyperlink's): its element is left out, as before 17.3.8, and now reported */
	@Test
	public void aLinkWhoseWriterFailsIsLeftOutAndReported() throws Exception {
		FOSettings s = settings(linkInTheMiddle(), null);
		s.setHyperlinkHandler(THROWS);
		String text = text(fo(s));
		assertTrue(text, text.contains("THE LINK") && text.contains("with its paragraph.") && text.contains("AFTER the link."));
		assertFalse("the link's text", text.contains("goes"));
		List<ConversionReport.Entry> out = s.getReport().getLeftOut();
		assertEquals(out.toString(), 1, out.size());
		assertTrue(out.get(0).getDetail(), out.get(0).getDetail().startsWith("a hyperlink (w:hyperlink) in /word/document.xml: "));

		FOSettings strict = settings(linkInTheMiddle(), ErrorHandling.STRICT);
		strict.setHyperlinkHandler(THROWS);
		ByteArrayOutputStream fo = new ByteArrayOutputStream();
		try {
			Docx4J.toFO(strict, fo, Docx4J.FLAG_NONE);
			fail("strict, and a link left out");
		} catch (Docx4JException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith("render.element.failed: a hyperlink (w:hyperlink)"));
			assertTrue("the writer's own exception kept", e.getCause().getCause() instanceof IllegalStateException);
		}
		assertEquals(0, fo.size());
	}

	// ------------------------------------------------------------------ strict

	/** Strict: the conversion throws, naming the element; nothing is written */
	@Test
	public void strictThrowsNamingTheElement() throws Exception {
		FailingMapper m = new FailingMapper();
		FOSettings s = settings(failingParagraphInTheMiddle(m), ErrorHandling.STRICT);
		s.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		m.armed = true;
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try {
			Docx4J.toFO(s, out, Docx4J.FLAG_NONE);
			fail("strict, and a paragraph failed");
		} catch (Docx4JException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith("render.element.failed: a paragraph (w:p)"));
			assertTrue(e.getCause() instanceof OutputIncompleteException);
			OutputIncompleteException x = (OutputIncompleteException) e.getCause();
			assertTrue("the element's own exception kept", x.getCause() instanceof IllegalStateException);
			assertEquals(ConversionReport.ELEMENT_FAILED, x.getEntry().getCode());
			assertTrue(x.getEntry().isFatal());
		}
		assertEquals("none of the FO written", 0, out.size());
		assertSame(ConversionReport.ELEMENT_FAILED, s.getReport().getFirstFatal().getCode());
	}

	/** Strict, PDF: no PDF */
	@Test
	public void strictMakesNoPdf() throws Exception {
		FailingMapper m = new FailingMapper();
		FOSettings s = settings(failingParagraphInTheMiddle(m), ErrorHandling.STRICT);
		m.armed = true;
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try {
			Docx4J.toFO(s, out, Docx4J.FLAG_NONE);
			fail("strict, and a paragraph failed");
		} catch (Docx4JException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith("render.element.failed"));
		}
		assertEquals(0, out.size());
	}

	/** Strict refuses content docx4j leaves out of its own accord too (D1c): a picture whose part holds no data */
	@Test
	public void strictRefusesAPictureLeftOut() throws Exception {
		WordprocessingMLPackage missing = WordprocessingMLPackage.load(new ByteArrayInputStream(
				withoutEntries(save(withPicture()), "word/media/")));

		FOSettings best = settings(missing, null);
		String text = text(fo(best));
		assertTrue(text, text.contains("TEXT AFTER the picture"));
		List<ConversionReport.Entry> out = best.getReport().getLeftOut();
		assertEquals(out.toString(), 1, out.size());
		assertEquals("render.picture.missing", out.get(0).getCode());

		FOSettings strict = settings(missing, ErrorHandling.STRICT);
		ByteArrayOutputStream fo = new ByteArrayOutputStream();
		try {
			Docx4J.toFO(strict, fo, Docx4J.FLAG_NONE);
			fail("strict, and a picture left out");
		} catch (Docx4JException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith("render.picture.missing: "));
			assertEquals("render.picture.missing", ((OutputIncompleteException) e.getCause()).getEntry().getCode());
		}
		assertEquals(0, fo.size());
	}

	/** A picture part of no bytes is a picture whose part holds no data, as Word takes it (round cr089-brk1, p02: the
	 *  same placeholder as p01's absent part): reported, and refused under strict.  Until 17.3.8 FOP drew its own
	 *  placeholder and nothing was reported.  CR-089 U7. */
	@Test
	public void aPicturePartOfNoBytesIsAPictureLeftOut() throws Exception {
		WordprocessingMLPackage empty = WordprocessingMLPackage.load(new ByteArrayInputStream(
				withEmptyEntries(save(withPicture()), "word/media/")));

		FOSettings best = settings(empty, null);
		String text = text(fo(best));
		assertTrue(text, text.contains("TEXT AFTER the picture"));
		List<ConversionReport.Entry> out = best.getReport().getLeftOut();
		assertEquals(out.toString(), 1, out.size());
		assertEquals("render.picture.missing", out.get(0).getCode());

		FOSettings strict = settings(empty, ErrorHandling.STRICT);
		try {
			Docx4J.toFO(strict, new ByteArrayOutputStream(), Docx4J.FLAG_NONE);
			fail("strict, and a picture left out");
		} catch (Docx4JException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith("render.picture.missing: "));
		}
	}

	/** Strict doesn't refuse what is drawn, only not as Word draws it (D1c): reported, not left out */
	@Test
	public void strictDrawsAnApproximation() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "BEFORE the shape.");
		mdp.getContent().add(el("<w:p><w:r><w:pict><v:rect style=\"width:100pt;height:50pt\" fillcolor=\"#4472c4\">"
				+ "<v:shadow on=\"t\" type=\"perspective\" color=\"#808080\" offset=\"0,0\" matrix=\"66847f,,,-32768f\"/>"
				+ "</v:rect></w:pict></w:r></w:p>"));
		para(mdp, "AFTER the shape.");

		FOSettings s = settings(p, ErrorHandling.STRICT);
		String text = text(fo(s));
		assertTrue(text, text.contains("AFTER the shape."));
		ConversionReport r = s.getReport();
		assertTrue(r.toString(), r.isComplete());
		boolean shadow = false;
		for (ConversionReport.Entry e : r.getEntries()) {
			if ("render.shape.vml_shadow".equals(e.getCode())) {
				shadow = true;
				assertFalse(e.isLeftOut());
				assertFalse(e.isFatal());
			}
		}
		assertTrue(r.toString(), shadow);
		assertNull(r.getFirstFatal());
	}

	// ------------------------------------------------------------------ the property, the setting, the report

	/** The property is the default; a conversion's own setting wins */
	@Test
	public void thePropertyIsTheDefaultAndARunOverridesIt() throws Exception {
		assertEquals(ErrorHandling.BEST_EFFORT, ErrorHandling.fromProperties());
		Docx4jProperties.setProperty(ErrorHandling.PROPERTY, "strict");
		assertEquals(ErrorHandling.STRICT, ErrorHandling.fromProperties());

		FailingMapper m = new FailingMapper();
		WordprocessingMLPackage p = failingParagraphInTheMiddle(m);
		FOSettings fromProperty = settings(p, null);
		m.armed = true;
		assertEquals(ErrorHandling.STRICT, fromProperty.getErrorHandling());
		try {
			fo(fromProperty);
			fail("strict by the property");
		} catch (Docx4JException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith("render.element.failed"));
		}

		m.armed = false;
		FOSettings ownSetting = settings(p, ErrorHandling.BEST_EFFORT);
		m.armed = true;
		assertTrue(text(fo(ownSetting)).contains("AFTER the paragraph."));
		assertEquals(1, ownSetting.getReport().getLeftOut().size());
	}

	/** docx4j.Convert.Out.Lossy, which no code read, is retired; false is read as strict where the new one isn't set */
	@Test
	public void lossyFalseIsStrict() {
		Docx4jProperties.setProperty("docx4j.Convert.Out.Lossy", "false");
		assertEquals(ErrorHandling.STRICT, ErrorHandling.fromProperties());
		Docx4jProperties.setProperty(ErrorHandling.PROPERTY, "best-effort");
		assertEquals("the new property wins", ErrorHandling.BEST_EFFORT, ErrorHandling.fromProperties());
		Docx4jProperties.setProperty(ErrorHandling.PROPERTY, "lenient");
		assertEquals("a value naming neither", ErrorHandling.BEST_EFFORT, ErrorHandling.fromProperties());
		assertEquals(ErrorHandling.STRICT, ErrorHandling.fromValue(" Strict "));
	}

	/** A report per conversion: the same settings run twice give a report each, not one of both */
	@Test
	public void aReportPerConversion() throws Exception {
		FailingMapper m = new FailingMapper();
		FOSettings s = settings(failingParagraphInTheMiddle(m), null);
		m.armed = true;
		fo(s);
		ConversionReport first = s.getReport();
		fo(s);
		ConversionReport second = s.getReport();
		assertFalse(first == second);
		assertEquals(1, second.getLeftOut().size());
		assertEquals(1, second.getLeftOut().get(0).getCount());
		assertNull("no report outside a conversion", ConversionReport.current());
	}

	/** A code the log writes once per JVM (a picture's effects, PictureEffects) is in every conversion's report (D1d) */
	@Test
	public void aCodeLoggedOncePerJvmIsInEachReport() throws Exception {
		WordprocessingMLPackage p = withPicture();
		org.docx4j.dml.wordprocessingDrawing.Inline inline = (org.docx4j.dml.wordprocessingDrawing.Inline)
				((org.docx4j.wml.Drawing) ((org.docx4j.wml.R) ((org.docx4j.wml.P) p.getMainDocumentPart().getContent().get(0))
						.getContent().get(1)).getContent().get(0)).getAnchorOrInline().get(0);
		org.docx4j.dml.picture.Pic pic = inline.getGraphic().getGraphicData().getPic();
		org.docx4j.dml.CTHSLEffect hsl = new org.docx4j.dml.CTHSLEffect();
		hsl.setHue(5400000);
		pic.getBlipFill().getBlip().getAlphaBiLevelOrAlphaCeilingOrAlphaFloor().add(hsl);
		for (int run = 1; run <= 2; run++) {
			FOSettings s = settings(p, null);
			fo(s);
			boolean found = false;
			for (ConversionReport.Entry e : s.getReport().getEntries()) {
				if ("render.picture.hsl".equals(e.getCode())) {
					found = true;
					assertFalse("drawn, not as Word draws it", e.isLeftOut());
				}
			}
			assertTrue("conversion " + run + ": " + s.getReport(), found);
		}
	}

	/** A w:br after an empty run: FOExporterVisitorGenerator.handleBr read the empty run's last child, at index -1, and
	 *  the paragraph failed (CR-089 round 2: the one document the guard saved; on 17.3.7 its whole PDF was lost). Now
	 *  converted, complete under strict. */
	@Test
	public void aBreakAfterAnEmptyRunIsConverted() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		mdp.getContent().add(el("<w:p><w:r><w:t>FIRST LINE</w:t></w:r><w:r/><w:r><w:br/><w:t>SECOND LINE</w:t></w:r></w:p>"));
		FOSettings s = settings(p, ErrorHandling.STRICT);
		String text = text(fo(s));
		assertTrue(text, text.contains("FIRST LINE") && text.contains("SECOND LINE"));
		assertTrue(s.getReport().toString(), s.getReport().isComplete());
	}

	/** A VML text box whose style has an empty entry ("z-index:1;;v-text-anchor:top"): FOPictWriterAbstract.getProperties
	 *  read the entry's value at index 1, the writer failed, and the drawing was dropped without a word (17.3.7) or
	 *  reported (phase 3; refused under strict, CR-089 round 2). Now drawn, complete under strict. */
	@Test
	public void aVmlTextBoxWithAnEmptyStyleEntryIsDrawn() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		mdp.getContent().add(el("<w:p><w:r><w:pict><v:shape style=\"position:absolute;margin-left:30pt;margin-top:9pt;width:200pt;height:40pt;z-index:1;;v-text-anchor:top\">"
				+ "<v:textbox><w:txbxContent><w:p><w:r><w:t>IN THE BOX</w:t></w:r></w:p></w:txbxContent></v:textbox></v:shape></w:pict></w:r></w:p>"));
		para(mdp, "AFTER the box.");
		FOSettings s = settings(p, ErrorHandling.STRICT);
		String text = text(fo(s));
		assertTrue(text, text.contains("IN THE BOX") && text.contains("AFTER the box."));
		assertTrue(s.getReport().toString(), s.getReport().isComplete());
	}

	// ------------------------------------------------------------------ a preprocess step that fails (D4)

	/** Best-effort: a preprocess step that throws is skipped, reported with its name and feature; the document is
	 *  converted (round 3: Q, R, U were lost whole, before the walk) */
	@Test
	public void bestEffortSkipsAPreprocessStepThatFailed() throws Exception {
		FOSettings s = settings(failingPreprocessStep(), null);
		String text = text(fo(s));
		assertTrue(text, text.contains("BEFORE the step.") && text.contains("AFTER the step."));
		List<ConversionReport.Entry> out = s.getReport().getLeftOut();
		assertEquals(out.toString(), 1, out.size());
		ConversionReport.Entry e = out.get(0);
		assertEquals(ConversionReport.PREPROCESS_FAILED, e.getCode());
		assertTrue(e.getDetail(), e.getDetail().startsWith(
				"FieldHyperlinkStyle (PP_COMMON_FIELD_HYPERLINK_STYLE): java.lang.IllegalStateException: a style that fails"));
		assertFalse(e.isFatal());
	}

	/** Strict: no output, the exception naming the step */
	@Test
	public void strictStopsAtAPreprocessStepThatFailed() throws Exception {
		FOSettings s = settings(failingPreprocessStep(), ErrorHandling.STRICT);
		s.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try {
			Docx4J.toFO(s, out, Docx4J.FLAG_NONE);
			fail("strict, and a preprocess step failed");
		} catch (Docx4JException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith("render.preprocess.failed: FieldHyperlinkStyle (PP_COMMON_FIELD_HYPERLINK_STYLE)"));
			assertTrue(e.getCause() instanceof OutputIncompleteException);
			assertTrue(e.getCause().getCause() instanceof IllegalStateException);
		}
		assertEquals("none of it written", 0, out.size());
	}

	/** A character style whose name can't be read by the preprocess step FieldHyperlinkStyle alone: the step fails,
	 *  nothing else does (the walk reads the same style) */
	public static final class StyleFailingInFieldHyperlinkStyle extends org.docx4j.wml.Style {
		@Override
		public org.docx4j.wml.Style.Name getName() {
			for (StackTraceElement f : new Throwable().getStackTrace()) {
				if (f.getClassName().endsWith(".preprocess.FieldHyperlinkStyle")) {
					throw new IllegalStateException("a style that fails");
				}
			}
			return super.getName();
		}
	}

	private static WordprocessingMLPackage failingPreprocessStep() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "BEFORE the step.");
		para(mdp, "AFTER the step.");
		StyleFailingInFieldHyperlinkStyle style = new StyleFailingInFieldHyperlinkStyle();
		style.setType("character");
		style.setStyleId("Trap");
		org.docx4j.wml.Style.Name name = new org.docx4j.wml.Style.Name();
		name.setVal("Trap");
		style.setName(name);
		mdp.getStyleDefinitionsPart().getJaxbElement().getStyle().add(style);
		return p;
	}

	/** A document with nothing left out: a complete report */
	@Test
	public void nothingLeftOut() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		para(p.getMainDocumentPart(), "Plain text.");
		FOSettings s = settings(p, ErrorHandling.STRICT);
		assertTrue(text(fo(s)).contains("Plain text."));
		assertTrue(s.getReport().isComplete());
		assertTrue(s.getReport().getEntries().isEmpty());
	}

	// ------------------------------------------------------------------ fixtures

	/** A paragraph whose second run names the font the mapper fails for: its first run is converted first */
	private static final String FAILING_P = "<w:p><w:r><w:t xml:space=\"preserve\">PARTLY WRITTEN </w:t></w:r>"
			+ "<w:r><w:rPr><w:rFonts w:ascii=\"" + BOOM + "\" w:hAnsi=\"" + BOOM + "\"/></w:rPr><w:t>BOOM</w:t></w:r></w:p>";

	private static WordprocessingMLPackage failingParagraphInTheMiddle(FailingMapper m) throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "BEFORE the paragraph.");
		mdp.getContent().add(el(FAILING_P));
		para(mdp, "AFTER the paragraph.");
		p.setFontMapper(m);
		return p;
	}

	private static final String LINK_P = "<w:p><w:r><w:t xml:space=\"preserve\">THE LINK </w:t></w:r>"
			+ "<w:hyperlink w:anchor=\"somewhere\"><w:r><w:t>goes</w:t></w:r></w:hyperlink>"
			+ "<w:r><w:t xml:space=\"preserve\"> with its paragraph.</w:t></w:r></w:p>";

	private static WordprocessingMLPackage linkInTheMiddle() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "BEFORE the link.");
		mdp.getContent().add(el(LINK_P));
		para(mdp, "AFTER the link.");
		return p;
	}

	private static WordprocessingMLPackage withPicture() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(im, "png", png);
		BinaryPartAbstractImage ip = BinaryPartAbstractImage.createImagePart(p, png.toByteArray());
		org.docx4j.wml.Drawing drawing = new org.docx4j.wml.Drawing();
		drawing.getAnchorOrInline().add(ip.createImageInline("f", "a", 1, 2, false));
		org.docx4j.wml.P para = mdp.createParagraphOfText("TEXT BEFORE the picture ");
		org.docx4j.wml.R r = new org.docx4j.wml.R();
		r.getContent().add(drawing);
		para.getContent().add(r);
		org.docx4j.wml.R after = new org.docx4j.wml.R();
		org.docx4j.wml.Text t = new org.docx4j.wml.Text();
		t.setValue(" TEXT AFTER the picture");
		t.setSpace("preserve");
		after.getContent().add(t);
		para.getContent().add(after);
		mdp.getContent().add(para);
		return p;
	}

	private static FOSettings settings(WordprocessingMLPackage p, ErrorHandling handling) throws Exception {
		FOSettings s = Docx4J.createFOSettings();
		s.setOpcPackage(p);
		if (handling != null) s.setErrorHandling(handling);
		return s;
	}

	private static String tc(String content) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr>" + content + "</w:tc>";
	}

	private static Object el(String xml) throws Exception {
		return XmlUtils.unmarshalString(xml.replaceFirst("<(w:[a-zA-Z]+)", "<$1 " + NS));
	}

	private static void para(MainDocumentPart mdp, String text) {
		mdp.getContent().add(mdp.createParagraphOfText(text));
	}

	private static byte[] save(WordprocessingMLPackage p) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		p.save(out);
		return out.toByteArray();
	}

	private static byte[] withoutEntries(byte[] docx, String prefix) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(docx)); ZipOutputStream zip = new ZipOutputStream(out)) {
			for (ZipEntry e; (e = in.getNextEntry()) != null;) {
				if (e.getName().startsWith(prefix)) continue;
				zip.putNextEntry(new ZipEntry(e.getName()));
				in.transferTo(zip);
				zip.closeEntry();
			}
		}
		return out.toByteArray();
	}

	private static byte[] withEmptyEntries(byte[] docx, String prefix) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(docx)); ZipOutputStream zip = new ZipOutputStream(out)) {
			for (ZipEntry e; (e = in.getNextEntry()) != null;) {
				zip.putNextEntry(new ZipEntry(e.getName()));
				if (!e.getName().startsWith(prefix)) in.transferTo(zip);
				zip.closeEntry();
			}
		}
		return out.toByteArray();
	}

	/** The visitor route's FO */
	private static Document fo(FOSettings settings) throws Exception {
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
		dbf.setNamespaceAware(true);
		return dbf.newDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
	}

	/** The visitor route's PDF (toFO, not toPDF, which a documents4j on the classpath would take) */
	private static byte[] pdf(FOSettings settings) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		return out.toByteArray();
	}

	private static void assertPdf(byte[] pdf) {
		assertNotNull(pdf);
		assertTrue("a PDF, " + pdf.length + " bytes", pdf.length > 4 && pdf[0] == '%' && pdf[1] == 'P' && pdf[2] == 'D' && pdf[3] == 'F');
	}

	private static String text(Document fo) {
		return fo.getDocumentElement().getTextContent();
	}
}
