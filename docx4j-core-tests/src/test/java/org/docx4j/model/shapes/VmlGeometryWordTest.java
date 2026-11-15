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
package org.docx4j.model.shapes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.dml.STPathFillMode;
import org.docx4j.vml.CTGroup;
import org.docx4j.vml.CTShapetype;
import org.docx4j.vml.VmlShapeElements;
import org.junit.BeforeClass;
import org.junit.Test;

import jakarta.xml.bind.JAXBElement;

/**
 * VML geometry against Word (CR-086 phase 1): each geometry probe of phase 0, read in its own document as Word read it,
 * resolved ({@link VmlShapes#resolve(VmlShapeElements, Object, Map)}) and evaluated at its box
 * ({@link VmlShapes.Resolved#outlines(double, double)}), against the paths Word 16.0.20326.20318's PDF drew for it
 * (shapes/cr086-word.tsv.gz, from CR-086-notes/export_test_paths.py), by CR-080 phase 1's measure
 * ({@link OutlineMeasure}) and within its 0.1 pt.
 */
public class VmlGeometryWordTest {

	/** Every path within this of Word's, in points (CR-080 phase 1's gate, CR-086 phase 1's). */
	private static final double TOLERANCE = 0.1;

	/** Where phase 0 put each shape's box on the page (its probes' frame). */
	private static final double X0 = 180, Y0 = 252;

	/**
	 * Probes whose drawing is paint, not geometry (phase 2's): their PDF has a shadow's copy or a line drawn with its
	 * arrowheads as one fill, so their paths aren't the geometry's alone.
	 */
	private static final java.util.Set<String> PAINT = new java.util.HashSet<String>(java.util.Arrays.asList(
			"vs32-02", "vs32-06", "vs32-10", // connectors with an endarrow: line and head one fill
			"vs33-10"));                     // a shadow

	/**
	 * Word's departure, by type: these 27 types Word shades as DrawingML's presets of them are shaded, with faces in its
	 * fill lightened and darkened ({@code lightenLess}, {@code lighten}, {@code darkenLess}, {@code darken}: 9DC3E6 drawn
	 * also as B0CFEB, C4DBF0, 7E9DB9, 5E758A), faces their VML shapetypes don't have. docx4j draws the outline and the
	 * fill and not the faces until phase 2 draws them (CR-086 D13 (a)); here their strokes and Word's first fill are held to the
	 * tolerance, and Word's faces must still be there.
	 */
	private static final java.util.Set<Integer> WORD_SHADES = new java.util.HashSet<Integer>(java.util.Arrays.asList(
			16, 22, 53, 54, 65, 84, 96, 97, 98, 102, 103, 104, 105, 107, 108,
			189, 190, 191, 192, 193, 194, 195, 196, 197, 198, 199, 200));

	private static final class Probe {
		String id, file;
		int page;
		final List<Path2D.Double> fills = new ArrayList<Path2D.Double>(), strokes = new ArrayList<Path2D.Double>();
	}

	private static final Map<String, Probe> PROBES = new LinkedHashMap<String, Probe>();
	/** Each file's document, and its probes' elements in page order. */
	private static final Map<String, Object> DOCS = new HashMap<String, Object>();
	private static final Map<String, List<VmlShapeElements>> PAGES = new HashMap<String, List<VmlShapeElements>>();

	@BeforeClass
	public static void read() throws Exception {
		try (InputStream in = new GZIPInputStream(VmlGeometryWordTest.class.getClassLoader().getResourceAsStream("shapes/cr086-word.tsv.gz"));
				BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String line; (line = r.readLine()) != null; ) {
				if (line.startsWith("#")) continue;
				String[] f = line.split("\t", -1);
				if (f[0].equals("D")) {
					Object doc = XmlUtils.unmarshalString(f[2]);
					DOCS.put(f[1], doc);
					PAGES.put(f[1], elements(doc));
					continue;
				}
				Probe p = new Probe();
				p.id = f[1];
				p.file = f[2];
				p.page = Integer.parseInt(f[3]);
				if (!f[4].isEmpty()) {
					for (String draw : f[4].split(";")) {
						(draw.startsWith("F") ? p.fills : p.strokes).add(OutlineMeasure.path(draw.substring(2)));
					}
				}
				PROBES.put(p.id, p);
			}
		}
		assertEquals(11, DOCS.size());
		assertEquals(494, PROBES.size());
	}

	/** The shape element of each w:pict or w:object, in document order: page n's probe is the n-th. */
	private static List<VmlShapeElements> elements(Object doc) {
		final List<VmlShapeElements> out = new ArrayList<VmlShapeElements>();
		new TraversalUtil(doc, new TraversalUtil.CallbackImpl() {
			@Override
			public List<Object> apply(Object o) {
				Object u = XmlUtils.unwrap(o);
				List<Object> any = u instanceof org.docx4j.wml.Pict ? ((org.docx4j.wml.Pict) u).getAnyAndAny()
						: u instanceof org.docx4j.wml.CTObject ? ((org.docx4j.wml.CTObject) u).getAnyAndAny() : null;
				if (any == null) return null;
				VmlShapeElements found = null;
				for (Object a : any) {
					Object v = a instanceof JAXBElement ? ((JAXBElement<?>) a).getValue() : a;
					if (v instanceof VmlShapeElements && !(v instanceof CTShapetype) && !(v instanceof CTGroup)) {
						found = (VmlShapeElements) v;
						break;
					}
				}
				out.add(found);
				return null;
			}
		});
		return out;
	}

	private static Map<String, String> style(String css) {
		Map<String, String> out = new HashMap<String, String>();
		if (css == null) return out;
		for (String decl : css.split(";")) {
			int c = decl.indexOf(':');
			if (c > 0) out.put(decl.substring(0, c).trim().toLowerCase(Locale.ROOT), decl.substring(c + 1).trim());
		}
		return out;
	}

	/** docx4j's drawing of a probe, in Word's frame: its fills and its strokes. */
	private static List<List<Path2D.Double>> ours(Probe p, ShapeOutlines[] got, boolean[] shaded) {
		VmlShapeElements e = PAGES.get(p.file).get(p.page - 1);
		assertNotNull(p.id + ": no element on page " + p.page, e);
		VmlShapes.Resolved r = VmlShapes.resolve(e, DOCS.get(p.file), null);
		Map<String, String> st = style(r.getStyle());
		double w = VmlShapes.length(st.get("width"), 0), h = VmlShapes.length(st.get("height"), 0);
		double x = VmlShapes.length(st.get("margin-left"), 0), y = VmlShapes.length(st.get("margin-top"), 0);
		ShapeOutlines o = r.outlines(w, h);
		got[0] = o;
		shaded[0] = r.getShapetype() != null && r.getShapetype().getSpt() != null
				&& WORD_SHADES.contains(Math.round(r.getShapetype().getSpt()));
		// the style's flip, then its turn, about the box's centre (phase 0 findings section 4), as phase 2 draws it
		AffineTransform toFrame = AffineTransform.getTranslateInstance(x - X0, y - Y0);
		String flip = st.getOrDefault("flip", "");
		double turn = st.containsKey("rotation") ? Double.parseDouble(st.get("rotation").replace("fd", "")) : 0;
		toFrame.rotate(Math.toRadians(turn), w / 2, h / 2);
		toFrame.translate(w / 2, h / 2);
		toFrame.scale(flip.contains("x") ? -1 : 1, flip.contains("y") ? -1 : 1);
		toFrame.translate(-w / 2, -h / 2);
		List<Path2D.Double> fills = new ArrayList<Path2D.Double>(), strokes = new ArrayList<Path2D.Double>();
		for (ShapeOutline s : o.getOutlines()) {
			Path2D.Double path = new Path2D.Double(s.getPath(), toFrame);
			if (r.isFilled() && s.getFill() != STPathFillMode.NONE) fills.add(path);
			if (r.isStroked() && s.isStroked()) strokes.add(path);
		}
		List<List<Path2D.Double>> out = new ArrayList<List<Path2D.Double>>();
		out.add(fills);
		out.add(strokes);
		return out;
	}

	/** Each probe of these files drawn by docx4j as Word drew it: its fills, and its strokes, within the tolerance. */
	private static void drawsAsWord(String... prefixes) {
		List<String> off = new ArrayList<String>();
		int n = 0, departs = 0;
		double worst = 0;
		for (Probe p : PROBES.values()) {
			boolean mine = false;
			for (String f : prefixes) mine |= p.id.startsWith(f + "-");
			if (!mine || PAINT.contains(p.id)) continue;
			n++;
			ShapeOutlines[] got = new ShapeOutlines[1];
			boolean[] shaded = new boolean[1];
			List<List<Path2D.Double>> ours = ours(p, got, shaded);
			String problem = got[0].getProblem();
			if (problem != null && !problem.equals(ShapeOutlines.VML_NO_GEOMETRY)) {
				off.add(p.id + ": " + problem + " " + got[0].getDetail());
				continue;
			}
			// a fill with no area paints nothing, whether or not Word's PDF has one; a shaded type's first fill only
			if (shaded[0]) {
				departs++;
				if (p.fills.size() < 2) off.add(p.id + ": a known departure (Word's shaded faces) no longer");
			}
			// (an action button's icon is a set of its own, which Word shades: the first set against Word's first fill)
			List<Path2D.Double> words = shaded[0] && !p.fills.isEmpty() ? p.fills.subList(0, 1) : p.fills;
			List<Path2D.Double> first = shaded[0] && !ours.get(0).isEmpty() ? ours.get(0).subList(0, 1) : ours.get(0);
			double df = OutlineMeasure.distance(OutlineMeasure.withArea(words), OutlineMeasure.withArea(first), true);
			double ds = OutlineMeasure.distance(p.strokes, ours.get(1), false);
			worst = Math.max(worst, Math.max(df, ds));
			if (df > TOLERANCE || ds > TOLERANCE) off.add(String.format("%s fill %.3f stroke %.3f", p.id, df, ds));
		}
		assertTrue("no probes", n > 0);
		assertTrue(off.size() + " of " + n + " off Word by more than " + TOLERANCE + " pt: " + off, off.isEmpty());
		System.out.println(String.join(", ", prefixes) + ": " + n + " probes (" + departs + " shaded by Word, their faces not drawn), the farthest "
				+ String.format("%.3f", worst) + " pt from Word's");
	}

	/** The preset elements: rect, oval, roundrect at each arcsize, line, polyline, arc, curve (vs10). */
	@Test
	public void thePresetElementsDrawAsWord() {
		drawsAsWord("vs10");
	}

	/** A shape's own path: each command, sets, coordsize and coordorigin, limo, its shapetype's path, none (vs11). */
	@Test
	public void ownPathsDrawAsWord() {
		drawsAsWord("vs11");
	}

	/** A type of Word's with no shapetype in the package: Word's built-in; one Word hasn't, nothing (vs12). */
	@Test
	public void builtInTypesDrawAsWord() {
		drawsAsWord("vs12");
	}

	/** Every type Word writes, with no shapetype in the package: its built-in definition (vs30, 140 types). */
	@Test
	public void everyBuiltInTypeDrawsAsWord() {
		drawsAsWord("vs30");
	}

	/** Every type Word writes, with its shapetype, each adjust value moved in turn (vs31). */
	@Test
	public void everyTypeAdjustedDrawsAsWord() {
		drawsAsWord("vs31");
	}

	/** Connectors: Word's three as it writes them, and the six it draws with no shapetype (vs32). */
	@Test
	public void connectorsDrawAsWord() {
		drawsAsWord("vs32");
	}

	/** The default coordsize of a shape's own path, with and without a type; a bare length in the style (vs33). */
	@Test
	public void defaultCoordsizesDrawAsWord() {
		drawsAsWord("vs33");
	}
}
