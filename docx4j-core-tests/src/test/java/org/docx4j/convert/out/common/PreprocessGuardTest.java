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
package org.docx4j.convert.out.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.docx4j.Docx4J;
import org.docx4j.TextUtils;
import org.docx4j.convert.out.ConversionFeatures;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.ErrorHandling;
import org.docx4j.convert.out.OutputIncompleteException;
import org.docx4j.openpackaging.exceptions.InvalidFormatException;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.relationships.Relationship;
import org.junit.Test;

/**
 * CR-089 D4: a preprocess step that throws is skipped under best-effort, the working copy as the step found it, and
 * reported ({@code render.preprocess.failed}, with the step); under strict the conversion stops, naming it.  A part the
 * working copy can't take is left out of it, reported.  Steps here are made for the test: one that changes the copy
 * part-way and then throws.
 */
public class PreprocessGuardTest {

	/** Features that make a working copy of the main document part */
	private static final Set<String> COPY = new HashSet<String>(Arrays.asList(
			ConversionFeatures.PP_COMMON_DEEP_COPY, ConversionFeatures.PP_COMMON_MOVE_BOOKMARKS));

	/** The same, with no copy: the steps change the caller's package */
	private static final Set<String> NO_COPY = new HashSet<String>(Arrays.asList(
			ConversionFeatures.PP_COMMON_MOVE_BOOKMARKS));

	private static final String UNREADABLE_TYPE = "http://example.org/docx4j/test/unreadable";

	/** A part whose content can't be read: as a part loaded lazily whose unmarshal throws (round 3's U) */
	public static final class UnreadablePart extends JaxbXmlPart<Object> {
		public UnreadablePart(PartName partName) throws InvalidFormatException {
			super(partName);
			setRelationshipType(UNREADABLE_TYPE);
			setContentType(new org.docx4j.openpackaging.contenttype.ContentType("application/xml"));
		}
		@Override
		public Object getJaxbElement() {
			throw new IllegalStateException("a part that can't be read");
		}
	}

	private final List<String> ran = new ArrayList<String>();

	/** Adds a paragraph of its own name */
	private Preprocess.Step adds(final String name) {
		return new Preprocess.Step(name, "PP_TEST_" + name, p -> {
			ran.add(name);
			MainDocumentPart mdp = p.getMainDocumentPart();
			mdp.getContent().add(mdp.createParagraphOfText(name));
		});
	}

	/** Adds a paragraph "<name> PART-WAY", then throws */
	private Preprocess.Step failsPartWay(final String name) {
		return new Preprocess.Step(name, "PP_TEST_" + name, p -> {
			ran.add(name);
			MainDocumentPart mdp = p.getMainDocumentPart();
			mdp.getContent().add(mdp.createParagraphOfText(name + " PART-WAY"));
			throw new IllegalStateException("a step that fails");
		});
	}

	private static WordprocessingMLPackage document() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		p.getMainDocumentPart().addParagraphOfText("ORIGINAL");
		return p;
	}

	private static String text(WordprocessingMLPackage p) throws Exception {
		StringBuilder sb = new StringBuilder();
		for (Object o : p.getMainDocumentPart().getContent()) {
			sb.append(TextUtils.getText(o)).append('|');
		}
		return sb.toString();
	}

	private static WordprocessingMLPackage copy(WordprocessingMLPackage p, Set<String> features) throws Exception {
		return (WordprocessingMLPackage) Preprocess.process((OpcPackage) p, features);
	}

	// ------------------------------------------------------------------ a step that fails

	/** Best-effort: the step is skipped, what it did before it threw taken out (the copy made again), the rest run */
	@Test
	public void aStepThatFailsIsSkippedTheCopyAsItFoundIt() throws Exception {
		WordprocessingMLPackage original = document();
		ConversionReport report = new ConversionReport(ErrorHandling.BEST_EFFORT);
		WordprocessingMLPackage working = copy(original, COPY);
		assertNotSame(original, working);

		WordprocessingMLPackage ret = Preprocess.runSteps(original, working, COPY,
				Arrays.asList(adds("A"), failsPartWay("B"), adds("C")), report);

		assertEquals("ORIGINAL|A|C|", text(ret));
		assertEquals("the caller's package untouched", "ORIGINAL|", text(original));
		assertEquals("A ran again on the copy made again", Arrays.asList("A", "B", "A", "C"), ran);

		List<ConversionReport.Entry> out = report.getLeftOut();
		assertEquals(out.toString(), 1, out.size());
		ConversionReport.Entry e = out.get(0);
		assertEquals(ConversionReport.PREPROCESS_FAILED, e.getCode());
		assertTrue(e.getDetail(), e.getDetail().startsWith("B (PP_TEST_B): java.lang.IllegalStateException: a step that fails"));
		assertTrue(e.getCause() instanceof IllegalStateException);
		assertFalse(e.isFatal());
		assertFalse(report.isComplete());
	}

	/** Two steps that fail: each skipped, each reported once */
	@Test
	public void twoStepsThatFailAreBothSkipped() throws Exception {
		WordprocessingMLPackage original = document();
		ConversionReport report = new ConversionReport(ErrorHandling.BEST_EFFORT);
		WordprocessingMLPackage ret = Preprocess.runSteps(original, copy(original, COPY), COPY,
				Arrays.asList(adds("A"), failsPartWay("B"), adds("C"), failsPartWay("D"), adds("E")), report);
		assertEquals("ORIGINAL|A|C|E|", text(ret));
		assertEquals(report.getLeftOut().toString(), 2, report.getLeftOut().size());
		assertEquals(1, report.getLeftOut().get(0).getCount());
		assertEquals(1, report.getLeftOut().get(1).getCount());
	}

	/** Strict: the conversion stops at the step, naming it; no later step runs */
	@Test
	public void strictStopsNamingTheStep() throws Exception {
		WordprocessingMLPackage original = document();
		ConversionReport report = new ConversionReport(ErrorHandling.STRICT);
		try {
			Preprocess.runSteps(original, copy(original, COPY), COPY,
					Arrays.asList(adds("A"), failsPartWay("B"), adds("C")), report);
			fail("strict, and a step failed");
		} catch (OutputIncompleteException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith("render.preprocess.failed: B (PP_TEST_B): "));
			assertTrue(e.getCause() instanceof IllegalStateException);
			assertSame(e.getEntry(), report.getFirstFatal());
		}
		assertEquals(Arrays.asList("A", "B"), ran);
	}

	/** With no working copy (PP_COMMON_DEEP_COPY off) the step is skipped as it left the package, the rest run */
	@Test
	public void withNoCopyTheStepIsSkippedAsItLeftThePackage() throws Exception {
		WordprocessingMLPackage original = document();
		ConversionReport report = new ConversionReport(ErrorHandling.BEST_EFFORT);
		WordprocessingMLPackage working = copy(original, NO_COPY);
		assertSame(original, working);
		WordprocessingMLPackage ret = Preprocess.runSteps(original, working, NO_COPY,
				Arrays.asList(adds("A"), failsPartWay("B"), adds("C")), report);
		assertSame(original, ret);
		assertEquals("ORIGINAL|A|B PART-WAY|C|", text(ret));
		assertEquals(Arrays.asList("A", "B", "C"), ran);
		assertEquals(1, report.getLeftOut().size());
	}

	/** Outside a conversion (no report) a step that fails stops the preprocess, as before 17.3.8 */
	@Test
	public void outsideAConversionTheStepsExceptionIsThrown() throws Exception {
		WordprocessingMLPackage original = document();
		try {
			Preprocess.runSteps(original, copy(original, COPY), COPY,
					Arrays.asList(adds("A"), failsPartWay("B"), adds("C")), null);
			fail("no report, and a step failed");
		} catch (IllegalStateException e) {
			assertEquals("a step that fails", e.getMessage());
		}
	}

	/** The steps the features ask for, by name and feature, in the order they run */
	@Test
	public void theStepsAreNamed() {
		Set<String> f = new HashSet<String>(Arrays.asList(ConversionFeatures.PP_COMMON_MOVE_BOOKMARKS,
				ConversionFeatures.PP_COMMON_RESOLVE_ALTERNATE_CONTENT, ConversionFeatures.PP_COMMON_CONTAINERIZATION));
		assertEquals("[ResolveAlternateContent (PP_COMMON_RESOLVE_ALTERNATE_CONTENT), BookmarkMover (PP_COMMON_MOVE_BOOKMARKS), "
				+ "AutoSpacingAfterFloatingTable (PP_COMMON_CONTAINERIZATION), Containerization (PP_COMMON_CONTAINERIZATION)]",
				Preprocess.steps(f).toString());
	}

	// ------------------------------------------------------------------ the working copy

	/** A part the copy can't read is left out of it, its relationship kept, and reported once */
	@Test
	public void aPartTheCopyCantReadIsLeftOutAndReported() throws Exception {
		WordprocessingMLPackage original = document();
		UnreadablePart bad = new UnreadablePart(new PartName("/word/unreadable.xml"));
		Relationship rel = original.getMainDocumentPart().addTargetPart(bad);

		ConversionReport report = new ConversionReport(ErrorHandling.BEST_EFFORT);
		WordprocessingMLPackage working;
		try (ConversionReport.Binding b = report.bind()) {
			working = copy(original, COPY);
		}
		assertNotNull("the copy is made", working.getMainDocumentPart());
		assertEquals("ORIGINAL|", text(working));
		assertNull("left out of the copy", working.getParts().get(new PartName("/word/unreadable.xml")));
		assertNotNull("its relationship kept", working.getMainDocumentPart().getRelationshipsPart().getRelationshipByID(rel.getId()));

		List<ConversionReport.Entry> out = report.getLeftOut();
		assertEquals(out.toString(), 1, out.size());
		assertEquals(ConversionReport.PREPROCESS_FAILED, out.get(0).getCode());
		assertTrue(out.get(0).getDetail(), out.get(0).getDetail().startsWith(
				"PartialDeepCopy (PP_COMMON_DEEP_COPY), the part /word/unreadable.xml: java.lang.IllegalStateException"));
	}

	/** ... under strict the conversion stops there */
	@Test
	public void strictStopsAtAPartTheCopyCantRead() throws Exception {
		WordprocessingMLPackage original = document();
		original.getMainDocumentPart().addTargetPart(new UnreadablePart(new PartName("/word/unreadable.xml")));
		ConversionReport report = new ConversionReport(ErrorHandling.STRICT);
		try (ConversionReport.Binding b = report.bind()) {
			copy(original, COPY);
			fail("strict, and a part couldn't be copied");
		} catch (OutputIncompleteException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith(
					"render.preprocess.failed: PartialDeepCopy (PP_COMMON_DEEP_COPY), the part /word/unreadable.xml"));
		}
	}

	/** ... and outside a conversion, as Docx4J.clone, the copy throws as before 17.3.8 */
	@Test
	public void outsideAConversionACopyThatFailsThrows() throws Exception {
		WordprocessingMLPackage original = document();
		original.getMainDocumentPart().addTargetPart(new UnreadablePart(new PartName("/word/unreadable.xml")));
		try {
			Docx4J.clone(original);
			fail("no hook, and a part couldn't be copied");
		} catch (IllegalStateException e) {
			assertEquals("a part that can't be read", e.getMessage());
		}
	}

	/** Round 3's R: a story part whose content is null (named, not in the zip) is copied as null, not a failure */
	@Test
	public void aPartWithNoContentIsCopiedAsNull() throws Exception {
		WordprocessingMLPackage original = document();
		FootnotesPart fp = new FootnotesPart();
		original.getMainDocumentPart().addTargetPart(fp);
		assertNull(fp.getJaxbElement());

		WordprocessingMLPackage working = Docx4J.clone(original); // no hook: it would throw, as it did until 17.3.8
		FootnotesPart copied = working.getMainDocumentPart().getFootnotesPart();
		assertNotNull(copied);
		assertNotSame(fp, copied);
		assertNull(copied.getJaxbElement());
	}
}
