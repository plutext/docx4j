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
package org.docx4j.openpackaging.parts.DrawingML;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.XmlUtils;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.dml.diagram2008.CTGroupShape;
import org.docx4j.dml.diagram2008.CTShape;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.junit.Test;

/**
 * A SmartArt's drawing cache ({@code word/diagrams/drawingN.xml}, {@code dsp:drawing}) is read as
 * the {@link CTDrawing} it is, through the part's typed {@code getJaxbElement()} (CR-082 phase 0, D2).
 *
 * <p>Before 17.3.7 {@link DiagramDrawingPart} was declared {@code JaxbDmlPart<CTDataModel>}, so the
 * typed getter threw {@code ClassCastException: CTDrawing cannot be cast to CTDataModel} on every
 * file that has a cache.  The fixtures are the six in this module with a drawing part, Word-saved
 * and strict.  Each part is also found the way a renderer will find it: from the data part's
 * {@code dsp:dataModelExt relId}, a relationship of the main document part ([MS-ODRAWXML] 2.1.3).</p>
 */
public class DiagramDrawingPartTypedTest {

	private static final String[] FIXTURES = {
			"strict/strict-chart.docx",
			"strict/strict-smartart.docx",
			"text-extraction/extraction-probe.word-resave.docx",
			"text-extraction/phase0/evidence/extraction-probe-r2-word-save.docx",
			"text-extraction/phase0/evidence/extraction-probe-r3-word-save.docx",
			"text-extraction/phase0/evidence/extraction-probe-v1-word-repaired.docx" };

	private static final Pattern DATA_MODEL_EXT_REL_ID = Pattern.compile("dataModelExt\\b[^>]*\\brelId=\"([^\"]+)\"");

	private static WordprocessingMLPackage load(String resource) throws Exception {
		try (InputStream is = DiagramDrawingPartTypedTest.class.getClassLoader().getResourceAsStream(resource)) {
			assertNotNull(resource, is);
			return WordprocessingMLPackage.load(is);
		}
	}

	private static List<DiagramDrawingPart> drawingParts(WordprocessingMLPackage pkg) {
		List<DiagramDrawingPart> found = new ArrayList<>();
		for (Part p : pkg.getParts().getParts().values()) {
			if (p instanceof DiagramDrawingPart) found.add((DiagramDrawingPart) p);
		}
		return found;
	}

	private static int shapes(CTGroupShape group) {
		int n = 0;
		for (Object o : group.getSpOrGrpSp()) {
			if (o instanceof CTShape) n++;
			else if (o instanceof CTGroupShape) n += shapes((CTGroupShape) o);
		}
		return n;
	}

	private static void checkTyped(String resource, DiagramDrawingPart part) {
		CTDrawing drawing = part.getJaxbElement();   // threw ClassCastException before 17.3.7
		assertNotNull(resource + " " + part.getPartName(), drawing.getSpTree());
		assertTrue(resource + " " + part.getPartName() + " has no dsp:sp", shapes(drawing.getSpTree()) > 0);
	}

	@Test
	public void drawingPartIsTypedCTDrawing() throws Exception {
		for (String resource : FIXTURES) {
			WordprocessingMLPackage pkg = load(resource);
			List<DiagramDrawingPart> parts = drawingParts(pkg);
			assertEquals(resource, 1, parts.size());
			checkTyped(resource, parts.get(0));
		}
	}

	@Test
	public void drawingPartFoundFromDataModelExt() throws Exception {
		for (String resource : FIXTURES) {
			WordprocessingMLPackage pkg = load(resource);
			int located = 0;
			for (Part p : pkg.getParts().getParts().values()) {
				if (!(p instanceof DiagramDataPart)) continue;
				String xml = XmlUtils.marshaltoString(((DiagramDataPart) p).getJaxbElement(), true, false);
				Matcher m = DATA_MODEL_EXT_REL_ID.matcher(xml);
				assertTrue(resource + " " + p.getPartName() + " has no dsp:dataModelExt relId", m.find());
				Part target = pkg.getMainDocumentPart().getRelationshipsPart().getPart(m.group(1));
				assertTrue(resource + ": " + m.group(1) + " is " + target, target instanceof DiagramDrawingPart);
				assertSame(resource, drawingParts(pkg).get(0), target);
				located++;
			}
			assertEquals(resource, 1, located);
		}
	}

	@Test
	public void drawingPartTypedAfterSave() throws Exception {
		for (String resource : FIXTURES) {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			load(resource).save(out);
			WordprocessingMLPackage again = WordprocessingMLPackage.load(new ByteArrayInputStream(out.toByteArray()));
			List<DiagramDrawingPart> parts = drawingParts(again);
			assertEquals(resource, 1, parts.size());
			checkTyped(resource, parts.get(0));
		}
	}

	@Test
	public void newDrawingPartTakesCTDrawing() throws Exception {
		DiagramDrawingPart part = new DiagramDrawingPart();
		CTDrawing drawing = new CTDrawing();
		drawing.setSpTree(new CTGroupShape());
		part.setJaxbElement(drawing);
		assertSame(drawing, part.getJaxbElement());
	}
}
