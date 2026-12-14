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
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javax.xml.parsers.DocumentBuilderFactory;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.ErrorHandling;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.dml.wordprocessingDrawing.Inline;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.relationships.Relationship;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import com.sun.net.httpserver.HttpServer;

/**
 * CR-089 D3: a linked picture ({@code a:blip r:link}) in PDF output.  Not fetched by default: its frame left empty,
 * reported ({@code render.picture.linked}), refused under strict.  With
 * {@code docx4j.convert.out.images.fetchLinked=true}, fetched by docx4j (http and https only), once a URL, a host that
 * didn't answer not asked again.  HTML output unchanged.  A local HTTP server counts the requests.
 */
public class LinkedPicturesTest {

	private static final String FO = "http://www.w3.org/1999/XSL/Format";

	private HttpServer server;
	private final AtomicInteger hits = new AtomicInteger();
	private byte[] png;

	@Before
	public void serve() throws Exception {
		java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(im, "png", out);
		png = out.toByteArray();
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/pic.png", x -> {
			hits.incrementAndGet();
			x.sendResponseHeaders(200, png.length);
			try (OutputStream os = x.getResponseBody()) { os.write(png); }
		});
		server.createContext("/gone.png", x -> {
			hits.incrementAndGet();
			x.sendResponseHeaders(404, -1);
			x.close();
		});
		server.start();
	}

	@After
	public void stop() {
		server.stop(0);
		Docx4jProperties.setProperty("docx4j.convert.out.images.fetchLinked", "false");
	}

	private String url(String path) {
		return "http://127.0.0.1:" + server.getAddress().getPort() + path;
	}

	/** By default not fetched (no request made), its frame left empty, reported as left out, refused under strict */
	@Test
	public void byDefaultALinkedPictureIsNotFetched() throws Exception {
		WordprocessingMLPackage p = linked(url("/pic.png"), url("/pic.png"));
		FOSettings s = settings(p, null);
		Document fo = fo(s);
		assertTrue(text(fo).contains("AFTER the pictures."));
		NodeList g = fo.getElementsByTagNameNS(FO, "external-graphic");
		for (int i = 0; i < g.getLength(); i++) {
			assertEquals("the URL not written for FOP to fetch", "", ((Element) g.item(i)).getAttribute("src"));
		}
		assertEquals("no request", 0, hits.get());
		List<ConversionReport.Entry> out = s.getReport().getLeftOut();
		assertEquals(out.toString(), 1, out.size());
		assertEquals("render.picture.linked", out.get(0).getCode());
		assertEquals("both pictures", 2, out.get(0).getCount());
		assertTrue(out.get(0).getDetail(), out.get(0).getDetail().contains("not fetched"));

		try {
			Docx4J.toFO(settings(linked(url("/pic.png")), ErrorHandling.STRICT), new ByteArrayOutputStream(), Docx4J.FLAG_NONE);
			fail("strict, and a linked picture not fetched");
		} catch (Docx4JException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith("render.picture.linked: "));
		}
		assertEquals("no request under strict either", 0, hits.get());
	}

	/** With the property, fetched once a URL and drawn as an embedded picture is: the FO names no http URL */
	@Test
	public void withThePropertyItIsFetchedOnceAndDrawn() throws Exception {
		Docx4jProperties.setProperty("docx4j.convert.out.images.fetchLinked", "true");
		FOSettings s = settings(linked(url("/pic.png"), url("/pic.png")), ErrorHandling.STRICT);
		Document fo = fo(s);
		assertEquals("one request for the URL used twice", 1, hits.get());
		assertTrue(s.getReport().toString(), s.getReport().isComplete());
		NodeList g = fo.getElementsByTagNameNS(FO, "external-graphic");
		assertEquals(2, g.getLength());
		for (int i = 0; i < g.getLength(); i++) {
			String src = ((Element) g.item(i)).getAttribute("src");
			assertFalse(src, src.contains("http"));
		}
		assertPdf(pdf(settings(linked(url("/pic.png")), null)));
	}

	/** A fetch that fails (an HTTP error) leaves the picture out, reported with the reason */
	@Test
	public void aFailedFetchIsLeftOutAndReported() throws Exception {
		Docx4jProperties.setProperty("docx4j.convert.out.images.fetchLinked", "true");
		FOSettings s = settings(linked(url("/gone.png")), null);
		fo(s);
		List<ConversionReport.Entry> out = s.getReport().getLeftOut();
		assertEquals(out.toString(), 1, out.size());
		assertTrue(out.get(0).getDetail(), out.get(0).getDetail().contains("HTTP 404"));
	}

	/** Only http and https: a file: link is never read, even with the property */
	@Test
	public void aFileLinkIsNeverRead() throws Exception {
		Docx4jProperties.setProperty("docx4j.convert.out.images.fetchLinked", "true");
		java.io.File f = java.io.File.createTempFile("cr089-d3-", ".png");
		f.deleteOnExit();
		java.nio.file.Files.write(f.toPath(), png);
		FOSettings s = settings(linked(f.toURI().toString()), null);
		Document fo = fo(s);
		NodeList g = fo.getElementsByTagNameNS(FO, "external-graphic");
		for (int i = 0; i < g.getLength(); i++) {
			// a picture left out is its frame alone: an external-graphic with no source, at the picture's extent
			assertEquals("no source for the frame left empty", "", ((Element) g.item(i)).getAttribute("src"));
		}
		List<ConversionReport.Entry> out = s.getReport().getLeftOut();
		assertEquals(out.toString(), 1, out.size());
		assertTrue(out.get(0).getDetail(), out.get(0).getDetail().contains("the scheme is file"));
	}

	/** A host that doesn't answer is asked once a conversion: the second picture on it isn't waited for */
	@Test
	public void aDeadHostIsAskedOnce() throws Exception {
		Docx4jProperties.setProperty("docx4j.convert.out.images.fetchLinked", "true");
		int port;
		try (ServerSocket ss = new ServerSocket(0)) {
			port = ss.getLocalPort(); // closed again: nothing listens there
		}
		FOSettings s = settings(linked("http://127.0.0.1:" + port + "/a.png", "http://127.0.0.1:" + port + "/b.png"), null);
		fo(s);
		List<ConversionReport.Entry> out = s.getReport().getLeftOut();
		assertEquals(out.toString(), 2, out.size());
		assertTrue(out.get(0).getDetail(), out.get(0).getDetail().contains("didn't answer"));
		assertTrue(out.get(1).getDetail(), out.get(1).getDetail().contains("didn't answer earlier in this conversion"));
	}

	/** HTML output names the URL, as before: the reader's browser fetches it, not docx4j */
	@Test
	public void htmlNamesTheUrlAsBefore() throws Exception {
		HTMLSettings s = Docx4J.createHTMLSettings();
		s.setOpcPackage(linked(url("/pic.png")));
		s.setImageDirPath("");
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toHTML(s, out, Docx4J.FLAG_EXPORT_PREFER_NONXSL);
		String html = new String(out.toByteArray(), StandardCharsets.UTF_8);
		assertTrue(html, html.contains(url("/pic.png")));
		assertEquals(0, hits.get());
	}

	/**
	 * GHSA-c4jp-qf54-45hf: a picture's r:embed naming a relationship typed as a hyperlink, its target absolute and no
	 * TargetMode, saved and loaded again (the loader skips such a relationship, so the package loads and the picture
	 * has no part).  Until 17.3.9 the target went into the FO as the picture's source, and FOP fetched it, any scheme
	 * and host, past the External-only check of GHSA-f54w-7x3c-3fvv.  Now its frame is empty and it is reported, with
	 * or without docx4j.convert.out.images.fetchLinked, and no request is made.
	 */
	@Test
	public void aHyperlinkTypedPictureRelationshipIsNeverFetched() throws Exception {
		for (String fetch : new String[] { "false", "true" }) {
			Docx4jProperties.setProperty("docx4j.convert.out.images.fetchLinked", fetch);
			FOSettings s = settings(reloaded(embedded(Namespaces.HYPERLINK, null, url("/pic.png"))), null);
			Document fo = fo(s);
			assertNoSource(fo);
			assertEquals("no request (fetchLinked=" + fetch + ")", 0, hits.get());
			assertMissing(s);
			// and on to a PDF: FOP is given nothing to open
			pdf(settings(reloaded(embedded(Namespaces.HYPERLINK, null, url("/pic.png"))), null));
			assertEquals("no request rendering the PDF (fetchLinked=" + fetch + ")", 0, hits.get());
		}
	}

	/** The same shape with a file: target: never read, the FO naming no source  (GHSA-c4jp-qf54-45hf) */
	@Test
	public void aHyperlinkTypedPictureRelationshipToAFileIsNeverRead() throws Exception {
		java.io.File f = java.io.File.createTempFile("ghsa-c4jp-", ".png");
		f.deleteOnExit();
		java.nio.file.Files.write(f.toPath(), png);
		FOSettings s = settings(reloaded(embedded(Namespaces.HYPERLINK, null, f.toURI().toString())), null);
		assertNoSource(fo(s));
		assertMissing(s);
	}

	/** An image or hyperlink relationship with no TargetMode, or Internal, to an absolute URL, or one to a part not in
	 *  the package: the package refused at load, or no part and so no source, reported; External alone goes to
	 *  LinkedPictures  (GHSA-c4jp-qf54-45hf) */
	@Test
	public void aPictureWhoseRelationshipNamesNoPartHasNoSource() throws Exception {
		String[][] cases = {
			{ Namespaces.IMAGE, null, url("/pic.png") },
			{ Namespaces.IMAGE, "Internal", url("/pic.png") },
			{ Namespaces.HYPERLINK, "Internal", url("/pic.png") },
			{ Namespaces.IMAGE, null, "media/not-in-the-package.png" },
		};
		int loaded = 0;
		for (String[] c : cases) {
			WordprocessingMLPackage p;
			try {
				p = reloaded(embedded(c[0], c[1], c[2]));
			} catch (Docx4JException e) {
				continue; // the loader refuses the package: nothing to convert (an image relationship to an absolute URL)
			}
			loaded++;
			FOSettings s = settings(p, null);
			assertNoSource(fo(s));
			assertMissing(s);
			assertEquals(java.util.Arrays.toString(c), 0, hits.get());
		}
		assertTrue("a hyperlink one and the missing part load", loaded >= 2);
	}

	// ------------------------------------------------------------------ fixtures

	/** A paragraph of a picture per target, each an a:blip r:link to an external image relationship */
	private WordprocessingMLPackage linked(String... targets) throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		mdp.getContent().add(mdp.createParagraphOfText("BEFORE the pictures."));
		BinaryPartAbstractImage ip = BinaryPartAbstractImage.createImagePart(p, png);
		for (String target : targets) {
			Relationship rel = new org.docx4j.relationships.ObjectFactory().createRelationship();
			rel.setType(Namespaces.IMAGE);
			rel.setTarget(target);
			rel.setTargetMode("External");
			mdp.getRelationshipsPart().addRelationship(rel);
			Inline inline = ip.createImageInline("f", "a", 1, 2, false);
			org.docx4j.dml.CTBlip blip = inline.getGraphic().getGraphicData().getPic().getBlipFill().getBlip();
			blip.setEmbed(null);
			blip.setLink(rel.getId());
			org.docx4j.wml.Drawing drawing = new org.docx4j.wml.Drawing();
			drawing.getAnchorOrInline().add(inline);
			org.docx4j.wml.R r = new org.docx4j.wml.R();
			r.getContent().add(drawing);
			org.docx4j.wml.P para = new org.docx4j.wml.P();
			para.getContent().add(r);
			mdp.getContent().add(para);
		}
		mdp.getContent().add(mdp.createParagraphOfText("AFTER the pictures."));
		return p;
	}

	/**
	 * A package (as bytes) holding one picture whose a:blip r:embed names a relationship of this type, mode and target.
	 * docx4j won't save such a relationship, so the package is saved with an External image relationship and its
	 * relationships part rewritten, as a document from outside may be written.
	 */
	private byte[] embedded(String type, String mode, String target) throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		mdp.getContent().add(mdp.createParagraphOfText("BEFORE the picture."));
		BinaryPartAbstractImage ip = BinaryPartAbstractImage.createImagePart(p, png);
		Inline inline = ip.createImageInline("f", "a", 1, 2, false);
		Relationship rel = new org.docx4j.relationships.ObjectFactory().createRelationship();
		rel.setType(Namespaces.IMAGE);
		rel.setTarget("http://placeholder.invalid/x.png");
		rel.setTargetMode("External");
		mdp.getRelationshipsPart().addRelationship(rel);
		inline.getGraphic().getGraphicData().getPic().getBlipFill().getBlip().setEmbed(rel.getId());
		org.docx4j.wml.Drawing drawing = new org.docx4j.wml.Drawing();
		drawing.getAnchorOrInline().add(inline);
		org.docx4j.wml.R r = new org.docx4j.wml.R();
		r.getContent().add(drawing);
		org.docx4j.wml.P para = new org.docx4j.wml.P();
		para.getContent().add(r);
		mdp.getContent().add(para);
		mdp.getContent().add(mdp.createParagraphOfText("AFTER the picture."));
		ByteArrayOutputStream saved = new ByteArrayOutputStream();
		p.save(saved);
		String replacement = "<Relationship Id=\"" + rel.getId() + "\" Type=\"" + type + "\" Target=\""
				+ target.replace("&", "&amp;") + "\"" + (mode == null ? "" : " TargetMode=\"" + mode + "\"") + "/>";
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		boolean done = false;
		try (java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new ByteArrayInputStream(saved.toByteArray()));
				java.util.zip.ZipOutputStream zout = new java.util.zip.ZipOutputStream(out)) {
			for (java.util.zip.ZipEntry e; (e = zin.getNextEntry()) != null;) {
				byte[] b = zin.readAllBytes();
				if ("word/_rels/document.xml.rels".equals(e.getName())) {
					String x = new String(b, StandardCharsets.UTF_8);
					String y = x.replaceAll("<Relationship[^>]*Id=\"" + rel.getId() + "\"[^>]*/>", java.util.regex.Matcher.quoteReplacement(replacement));
					done = !x.equals(y);
					b = y.getBytes(StandardCharsets.UTF_8);
				}
				zout.putNextEntry(new java.util.zip.ZipEntry(e.getName()));
				zout.write(b);
				zout.closeEntry();
			}
		}
		assertTrue("the relationship rewritten", done);
		return out.toByteArray();
	}

	/** Loaded, as a document from outside arrives */
	private static WordprocessingMLPackage reloaded(byte[] docx) throws Exception {
		return WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
	}

	private static void assertNoSource(Document fo) {
		assertTrue(text(fo).contains("AFTER the picture"));
		NodeList g = fo.getElementsByTagNameNS(FO, "external-graphic");
		for (int i = 0; i < g.getLength(); i++) {
			assertEquals("no source for the frame left empty", "", ((Element) g.item(i)).getAttribute("src"));
		}
	}

	private static void assertMissing(FOSettings s) {
		boolean found = false;
		for (ConversionReport.Entry e : s.getReport().getLeftOut()) found |= "render.picture.missing".equals(e.getCode());
		for (ConversionReport.Entry e : s.getReport().getEntries()) found |= "render.picture.missing".equals(e.getCode());
		assertTrue(s.getReport().toString(), found);
	}

	private static FOSettings settings(WordprocessingMLPackage p, ErrorHandling handling) throws Exception {
		FOSettings s = Docx4J.createFOSettings();
		s.setOpcPackage(p);
		if (handling != null) s.setErrorHandling(handling);
		return s;
	}

	private static Document fo(FOSettings settings) throws Exception {
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
		dbf.setNamespaceAware(true);
		return dbf.newDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
	}

	private static byte[] pdf(FOSettings settings) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		return out.toByteArray();
	}

	private static void assertPdf(byte[] pdf) {
		assertTrue("a PDF", pdf != null && pdf.length > 4 && pdf[0] == '%' && pdf[1] == 'P' && pdf[2] == 'D' && pdf[3] == 'F');
	}

	private static String text(Document fo) {
		return fo.getDocumentElement().getTextContent();
	}
}
