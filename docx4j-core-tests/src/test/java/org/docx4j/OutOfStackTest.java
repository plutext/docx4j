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
package org.docx4j;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.docx4j.convert.out.ConversionFeatures;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.ErrorHandling;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.convert.out.OutputIncompleteException;
import org.docx4j.convert.out.common.Preprocess;
import org.docx4j.model.fields.FieldUpdater;
import org.docx4j.model.images.AbstractWordXmlPicture;
import org.docx4j.model.images.ConversionImageHandler;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.exceptions.FlawedPackage;
import org.docx4j.openpackaging.exceptions.InvalidFormatException;
import org.docx4j.openpackaging.exceptions.LimitExceededException;
import org.docx4j.openpackaging.io3.Load3;
import org.docx4j.openpackaging.io3.stores.ZipPartStore;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.utils.BoundedRun;
import org.docx4j.utils.BoundedRun.Outcome;
import org.junit.Test;

/**
 * Running out of thread stack inside a load, a conversion, its preprocessing, a field update or a bind is a
 * {@link LimitExceededException} from that entry point, not a StackOverflowError (an Error, which passes a caller's
 * {@code catch (Exception)}); a part whose lazy unmarshal runs out of stack is an unreadable part; and a walk which
 * throws LimitExceededException at a bound of its own is reported in a conversion under its own code.
 *
 * <p>Each case overflows the stack from code of the test's own, reached through an extension point (an image
 * handler, a part store, a part class), so that it overflows whatever depth docx4j's own walks come to follow.
 * Each runs on a thread of {@link BoundedRun}'s, with the JVM's default stack.</p>
 */
public class OutOfStackTest {

	/** Recurses until the stack runs out */
	static int sink(int n) {
		return n == Integer.MAX_VALUE ? n : 1 + sink(n + 1);
	}

	private static byte[] png() throws Exception {
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(8, 6, java.awt.image.BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(img, "png", out);
		return out.toByteArray();
	}

	/** "BEFORE", a paragraph holding a picture, "AFTER" */
	private static WordprocessingMLPackage withPicture() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().addParagraphOfText("BEFORE");
		BinaryPartAbstractImage part = BinaryPartAbstractImage.createImagePart(pkg, png());
		org.docx4j.dml.wordprocessingDrawing.Inline inline = part.createImageInline("p", "picture", 1, 2, 2880, false);
		org.docx4j.wml.R r = new org.docx4j.wml.R();
		org.docx4j.wml.Drawing drawing = new org.docx4j.wml.Drawing();
		drawing.getAnchorOrInline().add(inline);
		r.getContent().add(drawing);
		org.docx4j.wml.P p = new org.docx4j.wml.P();
		p.getContent().add(r);
		pkg.getMainDocumentPart().getContent().add(p);
		pkg.getMainDocumentPart().addParagraphOfText("AFTER");
		return pkg;
	}

	/** An image handler which does this when the conversion comes to the picture */
	private static ConversionImageHandler handler(final Callable<String> atThePicture) {
		return new ConversionImageHandler() {
			@Override
			public String handleImage(AbstractWordXmlPicture picture, Relationship relationship, BinaryPart part)
					throws Docx4JException {
				try {
					return atThePicture.call();
				} catch (RuntimeException e) {
					throw e;
				} catch (Exception e) {
					throw new Docx4JException(e.getMessage(), e);
				}
			}
		};
	}

	private static HTMLSettings settings(WordprocessingMLPackage pkg, ErrorHandling handling,
			Callable<String> atThePicture) throws Exception {
		HTMLSettings settings = Docx4J.createHTMLSettings();
		settings.setOpcPackage(pkg);
		settings.setErrorHandling(handling);
		settings.setImageHandler(handler(atThePicture));
		return settings;
	}

	private static Outcome<String> toHTML(final HTMLSettings settings, final int flags) {
		return BoundedRun.run("toHTML", () -> {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			Docx4J.toHTML(settings, out, flags);
			return out.toString("UTF-8");
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
	}

	/** Asserts the run threw, not an Error, with a LimitExceededException standing for the overflow in its chain */
	private static LimitExceededException assertNamed(Outcome<?> outcome, String walk) {
		Throwable t = outcome.thrown();
		assertNotNull(outcome.describe(), t);
		assertTrue(outcome.describe(), t instanceof Exception);
		LimitExceededException named = BoundedRun.inChain(t, LimitExceededException.class);
		assertNotNull(outcome.describe(), named);
		assertTrue(named.getMessage(), named.isStackOverflow());
		assertTrue(named.getMessage(), named instanceof FlawedPackage);
		assertEquals(LimitExceededException.NO_COUNT, named.getLimit());
		assertTrue(named.getMessage(), named.getCause() instanceof StackOverflowError);
		assertEquals(walk, named.getWalk());
		assertTrue(named.getMessage(), named.getMessage().startsWith(walk + ": "));
		assertTrue(named.getMessage(), named.getMessage().contains("OutOfStackTest.sink")); // where it recursed
		return named;
	}

	// ------------------------------------------------------------------ a conversion

	/**
	 * The stack runs out inside an element of the conversion: no output and a Docx4JException naming it, under
	 * best-effort as under strict, and the report says why.
	 */
	@Test
	public void aConversionOutOfStackIsNamedAndGivesNoOutput() throws Exception {
		for (ErrorHandling handling : ErrorHandling.values()) {
			HTMLSettings settings = settings(withPicture(), handling, () -> String.valueOf(sink(0)));
			Outcome<String> outcome = toHTML(settings, Docx4J.FLAG_EXPORT_PREFER_NONXSL);

			assertTrue(handling + ": " + outcome.describe(), outcome.thrown() instanceof Docx4JException);
			assertNamed(outcome, "converting the package");
			OutputIncompleteException incomplete = BoundedRun.inChain(outcome.thrown(), OutputIncompleteException.class);
			assertNotNull(handling.toString(), incomplete);
			assertEquals(handling.toString(), ConversionReport.STACK_OVERFLOW, incomplete.getEntry().getCode());
			assertTrue(outcome.thrown().getMessage(), outcome.thrown().getMessage().startsWith(ConversionReport.STACK_OVERFLOW));

			ConversionReport report = settings.getReport();
			assertNotNull(report.getFirstFatal());
			assertEquals(handling.toString(), ConversionReport.STACK_OVERFLOW, report.getFirstFatal().getCode());
			assertTrue(report.getFirstFatal().isLeftOut());
			assertNull("the report is this conversion's alone", ConversionReport.current());
		}
	}

	/**
	 * The same where code between the overflow and the exporter caught the Error and wrapped it in an exception (as
	 * a library which catches Throwable does): the element is not left out with the conversion going on; the
	 * conversion stops, under best-effort too, with one entry in its report.
	 */
	@Test
	public void aConversionOutOfStackWrappedOnTheWayIsNamed() throws Exception {
		HTMLSettings settings = settings(withPicture(), ErrorHandling.BEST_EFFORT, () -> {
			try {
				return String.valueOf(sink(0));
			} catch (StackOverflowError e) {
				throw new IllegalStateException("caught and wrapped", e);
			}
		});
		Outcome<String> outcome = toHTML(settings, Docx4J.FLAG_EXPORT_PREFER_NONXSL);
		assertTrue(outcome.describe(), outcome.thrown() instanceof Docx4JException);
		assertNamed(outcome, "converting the package");
		assertEquals(settings.getReport().toString(), 1, settings.getReport().getEntries().size());
		assertEquals(ConversionReport.STACK_OVERFLOW, settings.getReport().getFirstFatal().getCode());
	}

	/** The settings convert the next document as usual */
	@Test
	public void theNextConversionIsUnaffected() throws Exception {
		final boolean[] overflow = { true };
		HTMLSettings settings = settings(withPicture(), ErrorHandling.STRICT,
				() -> overflow[0] ? String.valueOf(sink(0)) : "picture.png");
		assertNamed(toHTML(settings, Docx4J.FLAG_EXPORT_PREFER_NONXSL), "converting the package");
		overflow[0] = false;
		Outcome<String> outcome = toHTML(settings, Docx4J.FLAG_EXPORT_PREFER_NONXSL);
		assertNull(outcome.describe(), outcome.thrown());
		assertTrue(outcome.value().contains("BEFORE") && outcome.value().contains("AFTER"));
		assertTrue(settings.getReport().toString(), settings.getReport().isComplete());
	}

	/**
	 * A walk which throws LimitExceededException at a bound of its own, in an element: under best-effort the
	 * element is left out and reported under render.limit.exceeded, the rest written; under strict, no output,
	 * naming it.  No stack overflow is involved, so neither is render.limit.stack_overflow.
	 */
	@Test
	public void aWalkPastItsOwnBoundLeavesItsElementOut() throws Exception {
		Callable<String> pastItsBound = () -> {
			throw new LimitExceededException("a chain in a test", 64, "at link 65");
		};

		HTMLSettings settings = settings(withPicture(), ErrorHandling.BEST_EFFORT, pastItsBound);
		Outcome<String> outcome = toHTML(settings, Docx4J.FLAG_EXPORT_PREFER_NONXSL);
		assertNull(outcome.describe(), outcome.thrown());
		assertTrue(outcome.value().contains("BEFORE") && outcome.value().contains("AFTER"));
		ConversionReport report = settings.getReport();
		assertEquals(report.toString(), 1, report.getLeftOut().size());
		ConversionReport.Entry entry = report.getLeftOut().get(0);
		assertEquals(ConversionReport.LIMIT_EXCEEDED, entry.getCode());
		assertFalse(entry.isFatal());
		assertTrue(entry.getDetail(), entry.getDetail().contains(
				"a chain in a test: deeper or longer than the limit of 64; at link 65"));
		LimitExceededException thrown = LimitExceededException.in(entry.getCause());
		assertNotNull(thrown);
		assertFalse(thrown.isStackOverflow());
		assertEquals(64, thrown.getLimit());
		assertEquals("a chain in a test", thrown.getWalk());

		final HTMLSettings strict = settings(withPicture(), ErrorHandling.STRICT, pastItsBound);
		Docx4JException e = BoundedRun.fails("toHTML, strict", Docx4JException.class, () -> {
			Docx4J.toHTML(strict, new ByteArrayOutputStream(), Docx4J.FLAG_EXPORT_PREFER_NONXSL);
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		OutputIncompleteException incomplete = BoundedRun.inChain(e, OutputIncompleteException.class);
		assertNotNull(e.toString(), incomplete);
		assertEquals(ConversionReport.LIMIT_EXCEEDED, incomplete.getEntry().getCode());
		assertNotNull(BoundedRun.inChain(e, LimitExceededException.class));
	}

	/** The code a reporting point uses for what an exception left out */
	@Test
	public void theCodeForAnException() {
		assertEquals("render.element.failed",
				ConversionReport.codeFor(new IllegalStateException("x"), ConversionReport.ELEMENT_FAILED));
		assertEquals("render.limit.exceeded", ConversionReport.codeFor(
				new RuntimeException(new LimitExceededException("w", 3)), ConversionReport.ELEMENT_FAILED));
		assertEquals("render.limit.stack_overflow", ConversionReport.codeFor(
				new RuntimeException(LimitExceededException.stackOverflow("w", new StackOverflowError())),
				ConversionReport.ELEMENT_FAILED));
		assertEquals("render.limit.stack_overflow", ConversionReport.codeFor(
				new RuntimeException(new StackOverflowError()), ConversionReport.PREPROCESS_FAILED));
		assertTrue(ConversionReport.leavesOut(ConversionReport.LIMIT_EXCEEDED));
		assertTrue(new ConversionReport(ErrorHandling.BEST_EFFORT).isFatal(ConversionReport.STACK_OVERFLOW));
		assertFalse(new ConversionReport(ErrorHandling.BEST_EFFORT).isFatal(ConversionReport.LIMIT_EXCEEDED));
		assertTrue(new ConversionReport(ErrorHandling.STRICT).isFatal(ConversionReport.LIMIT_EXCEEDED));
		assertEquals("w: deeper or longer than the limit of 3", new LimitExceededException("w", 3).getMessage());
	}

	// ------------------------------------------------------------------ preprocessing, fields, binding

	/** A main document part whose content, once armed, can't be reached for want of stack */
	public static final class ArmedMainPart extends MainDocumentPart {
		volatile boolean armed;

		public ArmedMainPart() throws InvalidFormatException {
			super();
		}

		@Override
		public org.docx4j.wml.Document getContents() throws Docx4JException {
			if (armed) sink(0);
			return super.getContents();
		}
	}

	private static WordprocessingMLPackage armed() throws Exception {
		WordprocessingMLPackage pkg = new WordprocessingMLPackage();
		ArmedMainPart main = new ArmedMainPart();
		org.docx4j.wml.Document document = new org.docx4j.wml.Document();
		document.setBody(new org.docx4j.wml.Body());
		main.setJaxbElement(document);
		pkg.addTargetPart(main);
		main.addParagraphOfText("TEXT");
		assertSame(main, pkg.getMainDocumentPart());
		main.armed = true;
		return pkg;
	}

	@Test
	public void preprocessingOutOfStackIsNamed() throws Exception {
		final WordprocessingMLPackage pkg = armed();
		final Set<String> features = new HashSet<String>(Arrays.asList(ConversionFeatures.PP_COMMON_MOVE_BOOKMARKS));
		Outcome<?> outcome = BoundedRun.run("Preprocess.process", () -> Preprocess.process(pkg, features),
				BoundedRun.DEFAULT_TIMEOUT_MS);
		assertSame(outcome.describe(), LimitExceededException.class, outcome.thrown().getClass());
		assertNamed(outcome, "preprocessing the package for conversion");
	}

	@Test
	public void aFieldUpdateOutOfStackIsNamed() throws Exception {
		final WordprocessingMLPackage pkg = armed();
		Outcome<?> outcome = BoundedRun.run("FieldUpdater.update", () -> {
			new FieldUpdater(pkg).only(Collections.singleton("DATE")).update(false);
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		assertSame(outcome.describe(), LimitExceededException.class, outcome.thrown().getClass());
		assertNamed(outcome, "updating the fields");
	}

	@Test
	public void aBindOutOfStackIsNamed() throws Exception {
		final WordprocessingMLPackage pkg = armed();
		Outcome<?> outcome = BoundedRun.run("Docx4J.bind", () -> {
			Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_REMOVE_SDT);
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		assertSame(outcome.describe(), LimitExceededException.class, outcome.thrown().getClass());
		assertNamed(outcome, "binding the content controls");
	}

	// ------------------------------------------------------------------ a load, and a part's lazy unmarshal

	/**
	 * A zip part store which, for the entry it is armed for, can't be read for want of stack; and, as the target of
	 * a save (a loaded package's save writes through its source store), can't write the part it is armed to save.
	 */
	static final class ArmedStore extends ZipPartStore {
		volatile String armedFor;
		volatile String armedForSave;

		ArmedStore(InputStream is) throws Docx4JException {
			super(is);
		}

		@Override
		public InputStream loadPart(String partName) throws Docx4JException {
			if (partName.equals(armedFor)) sink(0);
			return super.loadPart(partName);
		}

		@Override
		public void saveJaxbXmlPart(org.docx4j.openpackaging.parts.JaxbXmlPart part) throws Docx4JException {
			if (part.getPartName().getName().equals(armedForSave)) sink(0);
			super.saveJaxbXmlPart(part);
		}
	}

	private static byte[] docx() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().addParagraphOfText("TEXT");
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		pkg.save(out);
		return out.toByteArray();
	}

	private static byte[] entry(byte[] zip, String name) throws Exception {
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
			for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
				if (e.getName().equals(name)) return in.readAllBytes();
			}
		}
		return null;
	}

	@Test
	public void aLoadOutOfStackIsNamed() throws Exception {
		final ArmedStore store = new ArmedStore(new ByteArrayInputStream(docx()));
		store.armedFor = "[Content_Types].xml";
		Outcome<?> outcome = BoundedRun.run("Load3.get", () -> new Load3(store).get(), BoundedRun.DEFAULT_TIMEOUT_MS);
		assertSame(outcome.describe(), LimitExceededException.class, outcome.thrown().getClass());
		assertNamed(outcome, "loading the package");
	}

	/**
	 * A part whose lazy unmarshal runs out of stack is unreadable, as one whose unmarshal threw: each read of its
	 * content throws the same Docx4JException, whose cause names the overflow; the source is not read again; and a
	 * save writes the part's bytes as they were loaded.
	 */
	@Test
	public void aPartOutOfStackIsUnreadableAndItsBytesAreKept() throws Exception {
		byte[] docx = docx();
		final ArmedStore store = new ArmedStore(new ByteArrayInputStream(docx));
		final WordprocessingMLPackage pkg = (WordprocessingMLPackage) new Load3(store).get();
		final MainDocumentPart main = pkg.getMainDocumentPart();
		store.armedFor = "word/document.xml";

		Outcome<?> outcome = BoundedRun.run("getContents", () -> main.getContents(), BoundedRun.DEFAULT_TIMEOUT_MS);
		assertSame(outcome.describe(), Docx4JException.class, outcome.thrown().getClass());
		assertTrue(outcome.thrown().getMessage(), outcome.thrown().getMessage().contains("/word/document.xml"));
		assertNamed(outcome, "unmarshalling /word/document.xml");
		assertTrue(main.isContentUnreadable());

		store.armedFor = null; // the source would now read, and is not read again
		Outcome<?> again = BoundedRun.run("getContents, again", () -> main.getContents(), BoundedRun.DEFAULT_TIMEOUT_MS);
		assertSame(outcome.thrown(), again.thrown());
		assertTrue(main.isContentUnreadable());

		ByteArrayOutputStream saved = new ByteArrayOutputStream();
		pkg.save(saved);
		assertArrayEquals(entry(docx, "word/document.xml"), entry(saved.toByteArray(), "word/document.xml"));
	}

	// ------------------------------------------------------------------ a save

	/**
	 * The stack runs out while a part is written: the save throws the LimitExceededException naming it, from the
	 * package's save and from io3.Save's alike; and the next save, armed no longer, writes the package.
	 */
	@Test
	public void aSaveOutOfStackIsNamed() throws Exception {
		final ArmedStore store = new ArmedStore(new ByteArrayInputStream(docx()));
		final WordprocessingMLPackage pkg = (WordprocessingMLPackage) new Load3(store).get();
		pkg.getMainDocumentPart().getContents();
		store.armedForSave = "/word/document.xml";

		Outcome<?> outcome = BoundedRun.run("OpcPackage.save", () -> {
			pkg.save(new ByteArrayOutputStream());
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		assertSame(outcome.describe(), LimitExceededException.class, outcome.thrown().getClass());
		assertNamed(outcome, "saving the package");

		Outcome<?> direct = BoundedRun.run("io3.Save.save", () -> {
			new org.docx4j.openpackaging.io3.Save(pkg).save(new ByteArrayOutputStream());
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		assertSame(direct.describe(), LimitExceededException.class, direct.thrown().getClass());
		assertNamed(direct, "saving the package");

		store.armedForSave = null;
		ByteArrayOutputStream saved = new ByteArrayOutputStream();
		pkg.save(saved);
		assertNotNull(entry(saved.toByteArray(), "word/document.xml"));
	}

	/**
	 * Content built in code, nested deeper than the marshaller's recursion fits in the thread's stack (content
	 * controls 20,000 deep; a load refuses past 512, so only a program builds this): a zip save and a Flat OPC save
	 * each complete or throw the LimitExceededException naming the save, never the StackOverflowError itself.
	 */
	@Test
	public void aSaveOfContentNestedTooDeeplyIsNamed() throws Exception {
		WordprocessingMLPackage warm = WordprocessingMLPackage.createPackage(); // the marshaller's classes initialised
		warm.getMainDocumentPart().addParagraphOfText("x");                    // on this stack, not at the overflow
		warm.save(new ByteArrayOutputStream());
		Docx4J.save(warm, new ByteArrayOutputStream(), Docx4J.FLAG_SAVE_FLAT_XML);

		final WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		org.docx4j.wml.SdtBlock outer = new org.docx4j.wml.SdtBlock(), cur = outer;
		for (int i = 1; i < 20_000; i++) {
			org.docx4j.wml.SdtContentBlock content = new org.docx4j.wml.SdtContentBlock();
			org.docx4j.wml.SdtBlock next = new org.docx4j.wml.SdtBlock();
			content.getContent().add(next);
			cur.setSdtContent(content);
			cur = next;
		}
		org.docx4j.wml.SdtContentBlock last = new org.docx4j.wml.SdtContentBlock();
		last.getContent().add(pkg.getMainDocumentPart().createParagraphOfText("DEEP"));
		cur.setSdtContent(last);
		pkg.getMainDocumentPart().getContent().add(outer);

		for (final int flags : new int[] { Docx4J.FLAG_SAVE_ZIP_FILE, Docx4J.FLAG_SAVE_FLAT_XML }) {
			Outcome<?> outcome = BoundedRun.run("Docx4J.save, flags " + flags, () -> {
				Docx4J.save(pkg, new ByteArrayOutputStream(), flags);
				return null;
			}, BoundedRun.DEFAULT_TIMEOUT_MS);
			assertFalse(outcome.describe(), outcome.timedOut());
			if (outcome.thrown() == null) continue; // a marshaller which doesn't recurse per level: nothing to name
			assertSame(outcome.describe(), LimitExceededException.class, outcome.thrown().getClass());
			LimitExceededException named = (LimitExceededException) outcome.thrown();
			assertTrue(named.getMessage(), named.isStackOverflow());
			assertEquals("saving the package", named.getWalk());
			assertTrue(named.getMessage(), named.getCause() instanceof StackOverflowError);
		}
	}
}
