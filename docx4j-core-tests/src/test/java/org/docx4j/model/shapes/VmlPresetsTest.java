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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.geom.Rectangle2D;

import org.docx4j.XmlUtils;
import org.docx4j.vml.CTGroup;
import org.docx4j.vml.CTShape;
import org.docx4j.vml.VmlShapeElements;
import org.docx4j.wml.Pict;
import org.junit.Test;

import jakarta.xml.bind.JAXBElement;

/**
 * The VML preset elements and the shapes with no geometry (CR-086 phase 1): what Word draws for each is
 * {@link VmlGeometryWordTest}'s; here, the limits against hostile input (D8) and the notice for a shape Word draws
 * nothing for (D6's {@code render.shape.vml_no_geometry}).
 */
public class VmlPresetsTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\"";

	/** The first element of a w:pict holding this, resolved in its document. */
	private static VmlShapes.Resolved resolve(String vml) throws Exception {
		Object doc = XmlUtils.unmarshalString("<w:document " + NS + "><w:body><w:p><w:r><w:pict>" + vml
				+ "</w:pict></w:r></w:p></w:body></w:document>");
		Pict pict = (Pict) XmlUtils.unwrap(((org.docx4j.wml.R) ((org.docx4j.wml.P) ((org.docx4j.wml.Document) doc).getBody()
				.getContent().get(0)).getContent().get(0)).getContent().get(0));
		for (Object a : pict.getAnyAndAny()) {
			Object v = a instanceof JAXBElement ? ((JAXBElement<?>) a).getValue() : a;
			if (v instanceof VmlShapeElements && !(v instanceof org.docx4j.vml.CTShapetype)) {
				return VmlShapes.resolve((VmlShapeElements) v, doc, null);
			}
		}
		throw new AssertionError("no element");
	}

	private static String repeat(String s, int n) {
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < n; i++) b.append(s);
		return b.toString();
	}

	private static void isBox(ShapeOutlines o, String problem, double w, double h) {
		assertEquals(o.getDetail(), problem, o.getProblem());
		assertEquals(1, o.getOutlines().size());
		assertEquals(new Rectangle2D.Double(0, 0, w, h), o.getOutlines().get(0).getPath().getBounds2D());
	}

	@Test
	public void eachElementIsItsKind() throws Exception {
		assertEquals(VmlShapes.Kind.RECT, resolve("<v:rect style=\"width:10pt;height:10pt\"/>").getKind());
		assertEquals(VmlShapes.Kind.ROUNDRECT, resolve("<v:roundrect/>").getKind());
		assertEquals(VmlShapes.Kind.OVAL, resolve("<v:oval/>").getKind());
		assertEquals(VmlShapes.Kind.LINE, resolve("<v:line from=\"0,0\" to=\"1pt,1pt\"/>").getKind());
		assertEquals(VmlShapes.Kind.POLYLINE, resolve("<v:polyline points=\"0,0,1pt,1pt\"/>").getKind());
		assertEquals(VmlShapes.Kind.ARC, resolve("<v:arc/>").getKind());
		assertEquals(VmlShapes.Kind.CURVE, resolve("<v:curve/>").getKind());
		assertEquals(VmlShapes.Kind.SHAPE, resolve("<v:shape path=\"m0,0l1000,1000e\"/>").getKind());
		VmlShapes.Resolved g = resolve("<v:group coordsize=\"10,10\"><v:rect/></v:group>");
		assertEquals(VmlShapes.Kind.OTHER, g.getKind());
		assertFalse(g.hasGeometry());
		assertTrue(g.getElement() instanceof CTGroup);
	}

	/** A v:line is never filled, whatever it says (vs13-40); its points are offsets from its position, in EMU exactly. */
	@Test
	public void aLineIsNeverFilledAndItsPointsAreOffsets() throws Exception {
		VmlShapes.Resolved r = resolve("<v:line from=\"180pt,252pt\" to=\"1in,36pt\" filled=\"t\" fillcolor=\"red\"/>");
		assertFalse(r.isFilled());
		ShapeOutlines o = r.outlines(0, 0);
		assertNull(o.getProblem());
		Rectangle2D b = o.getOutlines().get(0).getPath().getBounds2D();
		assertEquals(72, b.getMinX(), 1e-9);
		assertEquals(36, b.getMinY(), 1e-9);
		assertEquals(180, b.getMaxX(), 1e-9);
		assertEquals(252, b.getMaxY(), 1e-9);
	}

	/** Word draws nothing for these, and docx4j says so, once, with the notice (CR-086 D6). */
	@Test
	public void noGeometryIsANotice() throws Exception {
		for (String vml : new String[] { "<v:shape style=\"width:10pt;height:10pt\"/>", // no path, no type (vs11-31)
				"<v:shape type=\"#_x0000_t9999\" style=\"width:10pt;height:10pt\"/>",          // no such type (vs12-13)
				"<v:shape o:spt=\"4\" style=\"width:10pt;height:10pt\"/>",                     // o:spt with no type (vs12-15)
				"<v:shapetype id=\"_x0000_t4\" o:spt=\"4\"/><v:shape type=\"#_x0000_t4\"/>",    // a shapetype of only o:spt (vs12-18)
				"<v:line/>",                                                                   // no from or to (vs10-20)
				"<v:polyline/>" }) {
			ShapeOutlines o = resolve(vml).outlines(10, 10);
			assertEquals(vml, ShapeOutlines.VML_NO_GEOMETRY, o.getProblem());
			assertTrue(vml, o.getOutlines().isEmpty());
		}
		// Word's own type, with no shapetype in the part: its built-in (vs12-03)
		assertNull(resolve("<v:shape type=\"#_x0000_t4\"/>").outlines(10, 10).getProblem());
	}

	/** D8: a v:polyline's points, a point's size, an arc's angles; each past its limit is the box and over_limit. */
	@Test
	public void hostileInputIsBounded() throws Exception {
		// at the limit, drawn
		String at = "0,0" + repeat(",1,1", VmlPresets.MAX_POINTS - 1);
		assertNull(resolve("<v:polyline points=\"" + at + "\"/>").outlines(10, 10).getProblem());
		// one past it
		isBox(resolve("<v:polyline points=\"" + at + ",2,2\"/>").outlines(10, 10), ShapeOutlines.OVER_LIMIT, 10, 10);
		// a million points: past the text limit before it is split
		isBox(resolve("<v:polyline points=\"0,0" + repeat(",1,1", 1000000) + "\"/>").outlines(10, 10), ShapeOutlines.OVER_LIMIT, 10, 10);
		// a coordinate past what 32 bits of EMU say, and one just within
		isBox(resolve("<v:line from=\"0,0\" to=\"200000pt,0\"/>").outlines(0, 0), ShapeOutlines.OVER_LIMIT, 0, 0);
		assertNull(resolve("<v:line from=\"0,0\" to=\"169000pt,0\"/>").outlines(0, 0).getProblem());
		// angles past 32 bits; and large ones within, reduced to a turn
		isBox(resolve("<v:arc startAngle=\"1000000000000\" endAngle=\"0\"/>").outlines(10, 10), ShapeOutlines.OVER_LIMIT, 10, 10);
		ShapeOutlines turns = resolve("<v:arc startAngle=\"-2000000000\" endAngle=\"2000000000\"/>").outlines(10, 10);
		assertNull(turns.getProblem());
		Rectangle2D whole = turns.getOutlines().get(0).getPath().getBounds2D(); // a whole turn: the ellipse
		assertEquals(10, whole.getWidth(), 0.01);
		assertEquals(10, whole.getHeight(), 0.01);
		// what can't be read
		isBox(resolve("<v:polyline points=\"0,0,x,1\"/>").outlines(10, 10), ShapeOutlines.BAD_GEOMETRY, 10, 10);
	}

	/** D8: a group 100 deep (the survey's deepest is 56) is indexed without running out of stack, its shape resolved. */
	@Test
	public void aDeepGroupIsBounded() throws Exception {
		String t = "<v:shapetype id=\"_x0000_t9001\" coordsize=\"21600,21600\" path=\"m0,0l21600,21600e\"/>";
		String inner = t + "<v:shape type=\"#_x0000_t9001\" style=\"width:10pt;height:10pt\"/>";
		String g = repeat("<v:group coordsize=\"10,10\">", 100) + inner + repeat("</v:group>", 100);
		Object doc = XmlUtils.unmarshalString("<w:document " + NS + "><w:body><w:p><w:r><w:pict>" + g
				+ "</w:pict></w:r></w:p></w:body></w:document>");
		CTShape s = (CTShape) found(doc);
		assertEquals("m0,0l21600,21600e", VmlShapes.resolve(s, doc).getPath());
	}

	private static Object found(Object doc) {
		final Object[] out = new Object[1];
		new org.docx4j.TraversalUtil(doc, new org.docx4j.TraversalUtil.CallbackImpl() {
			@Override
			public java.util.List<Object> apply(Object o) {
				Object u = XmlUtils.unwrap(o);
				if (u instanceof CTGroup && out[0] == null) out[0] = deepest((CTGroup) u);
				return null;
			}
		});
		return out[0];
	}

	private static Object deepest(CTGroup g) {
		for (JAXBElement<?> j : g.getPathOrFormulasOrHandles()) {
			Object v = j.getValue();
			if (v instanceof CTShape) return v;
			if (v instanceof CTGroup) return deepest((CTGroup) v);
		}
		return null;
	}

	/**
	 * CR-086 phase 3: a v:roundrect's text rectangle is 1 - cos 45 of its radius in (Office's spt 2's), a v:oval's the
	 * square inscribed (spt 3's), a v:rect's the box: read, by the FO, in the box less the text's insets (vs16-12, -13).
	 */
	@Test
	public void aRoundedRectanglesAndAnOvalsTextRectangle() throws Exception {
		// 127.6 by 62.8: vs16-12's box, 144 by 72 less 8.2 and 4.6 a side; arcsize .3 of 62.8 is 18.84, its 0.2929 5.52
		Rectangle2D t = resolve("<v:roundrect arcsize=\".3\"/>").outlines(127.6, 62.8).getTextRectangle();
		assertEquals(5.52, t.getMinX(), 0.01);
		assertEquals(5.52, t.getMinY(), 0.01);
		assertEquals(127.6 - 5.52, t.getMaxX(), 0.01);
		assertEquals(62.8 - 5.52, t.getMaxY(), 0.01);
		// 127.6 by 90.8, vs16-13's: 0.1464 of each side
		t = resolve("<v:oval/>").outlines(127.6, 90.8).getTextRectangle();
		assertEquals(18.69, t.getMinX(), 0.01);
		assertEquals(13.30, t.getMinY(), 0.01);
		t = resolve("<v:rect/>").outlines(100, 50).getTextRectangle();
		assertEquals(new Rectangle2D.Double(0, 0, 100, 50), t);
	}

	/**
	 * CR-086 phase 3: pixelLineWidth, pixelWidth and pixelHeight are Word's 1/300 inch: the picture shapetype's path
	 * (spt 75) round a 100pt picture with a 3pt line runs from -1.68 to 101.44, as Word strokes the frame (vs16-17)
	 */
	@Test
	public void aPicturesPathIsOutByWordsPixels() throws Exception {
		VmlShapes.Resolved r = resolve("<v:shape style=\"width:100pt;height:100pt\" type=\"#_x0000_t75\" stroked=\"t\" strokeweight=\"3pt\"/>");
		Rectangle2D b = r.outlines(100, 100).getOutlines().get(0).getPath().getBounds2D();
		assertEquals(-1.68, b.getMinX(), 0.005);
		assertEquals(-1.68, b.getMinY(), 0.005);
		assertEquals(101.44, b.getMaxX(), 0.005);
		assertEquals(101.44, b.getMaxY(), 0.005);
		// unstroked, the box
		b = resolve("<v:shape style=\"width:100pt;height:100pt\" type=\"#_x0000_t75\"/>").outlines(100, 100).getOutlines().get(0).getPath().getBounds2D();
		assertEquals(new Rectangle2D.Double(0, 0, 100, 100), b);
	}
}
