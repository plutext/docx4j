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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.dml.CTLineProperties;
import org.docx4j.dml.CTSolidColorFillProperties;
import org.docx4j.vml.VmlShapeElements;
import org.junit.Test;

/**
 * A VML shape's paint as Word draws it (CR-086 phase 2, phase 0 findings section 2): the one stroke-weight reader
 * (D11), the fill and line as DrawingML's, the shadows, the picture fills and the gap codes (D6).
 */
public class VmlPaintTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\" "
			+ "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"";

	private static final String AT = "style=\"position:absolute;width:144pt;height:72pt\"";

	/** The element, read in a document of its own */
	private static VmlShapes.Resolved el(String vml) throws Exception {
		Object doc = XmlUtils.unmarshalString("<w:document " + NS + "><w:body><w:p><w:r><w:pict>" + vml
				+ "</w:pict></w:r></w:p></w:body></w:document>");
		org.docx4j.wml.Pict p = (org.docx4j.wml.Pict) XmlUtils.unwrap(((org.docx4j.wml.R) ((org.docx4j.wml.P) ((org.docx4j.wml.Document) doc)
				.getBody().getContent().get(0)).getContent().get(0)).getContent().get(0));
		VmlShapeElements e = null;
		for (Object o : p.getAnyAndAny()) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof VmlShapeElements && !(u instanceof org.docx4j.vml.CTShapetype)) e = (VmlShapeElements) u;
		}
		return VmlShapes.resolve(e, doc, null);
	}

	private static VmlPaint paint(String vml) throws Exception {
		return VmlPaint.of(el(vml), 144, 72);
	}

	private static String rgb(Object fill) {
		return ((CTSolidColorFillProperties) fill).getSrgbClr().getVal();
	}

	// ------------------------------------------------------------------ D11: one stroke-weight reader

	@Test
	public void aBareStrokeWeightIsEmu() {
		assertEquals(1, VmlShapes.strokeWeight("12700", 0), 1e-9); // vs14-08
		assertEquals(2, VmlShapes.strokeWeight("25400", 0), 1e-9); // vs33-08
		assertEquals(2 / 12700.0, VmlShapes.strokeWeight("2", 0), 1e-12); // vs14-07: drawn 0.24
		assertEquals(1, VmlShapes.strokeWeight("1pt", 0), 1e-9);
		assertEquals(3, VmlShapes.strokeWeight("4px", 0), 1e-9);
		assertEquals(72 / 25.4, VmlShapes.strokeWeight("1mm", 0), 1e-9);
		assertEquals(9, VmlShapes.strokeWeight(null, 9), 1e-9);
		assertEquals(9, VmlShapes.strokeWeight("", 9), 1e-9);
		assertEquals(9, VmlShapes.strokeWeight("wide", 9), 1e-9);
		assertEquals(9, VmlShapes.strokeWeight("-12700", 9), 1e-9);
		// a bare length in style stays pixels (vs33-06)
		assertEquals(108, VmlShapes.length("144", 0), 1e-9);
	}

	@Test
	public void theWeightIsTheStrokesThenTheShapes() throws Exception {
		assertEquals(0.75, el("<v:rect " + AT + "/>").strokeWeightPt(), 1e-9);
		assertEquals(2, el("<v:rect " + AT + " strokeweight=\"25400\"/>").strokeWeightPt(), 1e-9);
		// v:stroke weight beats strokeweight (vs33-09), bare EMU too
		assertEquals(2 / 12700.0, el("<v:rect " + AT + " strokeweight=\"2pt\"><v:stroke weight=\"2\"/></v:rect>").strokeWeightPt(), 1e-12);
	}

	@Test
	public void wordsThinnestLineIsTheLeastDrawn() throws Exception {
		CTLineProperties ln = paint("<v:rect " + AT + " strokeweight=\"2\"/>").getLine();
		assertEquals(Math.round(VmlShapes.THINNEST_LINE * 12700), (long) ln.getW());
	}

	// ------------------------------------------------------------------ fills

	@Test
	public void theFillsDefaultsAndColours() throws Exception {
		assertEquals("FFFFFF", rgb(paint("<v:rect " + AT + "/>").getFill())); // vs13-01
		assertEquals("FF0000", rgb(paint("<v:rect " + AT + " fillcolor=\"blue\"><v:fill color=\"red\"/></v:rect>").getFill())); // vs13-11
		assertNull(paint("<v:rect " + AT + " filled=\"f\"/>").getFill());
		assertNull(paint("<v:rect " + AT + "><v:fill on=\"f\"/></v:rect>").getFill());
		// a line is never filled (vs13-40)
		assertNull(paint("<v:line from=\"0,0\" to=\"144pt,72pt\" filled=\"t\" fillcolor=\"red\"/>").getFill());
		CTSolidColorFillProperties half = (CTSolidColorFillProperties) paint("<v:rect " + AT + "><v:fill opacity=\"32768f\"/></v:rect>").getFill();
		assertEquals(50000, (int) half.getSrgbClr().getEGColorTransform().stream()
				.filter(j -> j.getValue() instanceof org.docx4j.dml.CTPositiveFixedPercentage).map(j -> ((org.docx4j.dml.CTPositiveFixedPercentage) j.getValue()).getVal())
				.findFirst().get());
	}

	@Test
	public void pictureFills() throws Exception {
		VmlPaint tile = paint("<v:rect " + AT + " fillcolor=\"red\"><v:fill r:id=\"rId9\" type=\"tile\" size=\"12pt,12pt\" origin=\".5,.5\"/></v:rect>");
		assertEquals(VmlPaint.Picture.Kind.TILE, tile.getPicture().getKind());
		assertEquals("rId9", tile.getPicture().getRelId());
		assertEquals(12, tile.getPicture().getSizeWidth(), 1e-9);
		assertEquals(0.5, tile.getPicture().getOriginY(), 1e-9);
		assertNull("a tile is the picture's alone (vs13-33)", tile.getFill());
		assertTrue(tile.getProblems().isEmpty());

		VmlPaint frame = paint("<v:rect " + AT + " fillcolor=\"red\"><v:fill r:id=\"rId9\" type=\"frame\" aspect=\"atLeast\"/></v:rect>");
		assertEquals("atLeast", frame.getPicture().getAspect());
		assertEquals("a frame over the fill (vs13-36)", "FF0000", rgb(frame.getFill()));

		VmlPaint pattern = paint("<v:rect " + AT + " fillcolor=\"red\"><v:fill r:id=\"rId9\" color2=\"yellow\" type=\"pattern\"/></v:rect>");
		assertEquals("FFFF00", pattern.getPicture().getColour2());
		assertTrue(pattern.getProblems().contains(VmlPaint.FILL));

		VmlPaint none = paint("<v:rect " + AT + " fillcolor=\"red\"><v:fill type=\"tile\"/></v:rect>");
		assertNull(none.getPicture());
		assertEquals("FF0000", rgb(none.getFill()));
		assertTrue(none.getProblems().contains(VmlPaint.FILL));
	}

	// ------------------------------------------------------------------ lines

	@Test
	public void theLinesDefaults() throws Exception {
		CTLineProperties rect = paint("<v:rect " + AT + "/>").getLine();
		assertEquals(9525, (long) rect.getW());
		assertEquals("000000", rect.getSolidFill().getSrgbClr().getVal());
		assertEquals("flat", rect.getCap().value());
		assertNotNull("a rectangle mitred", rect.getMiter());
		assertNotNull("an oval round", paint("<v:oval " + AT + "/>").getLine().getRound());
		assertNotNull("an arc mitred", paint("<v:arc " + AT + "/>").getLine().getMiter());
		assertNotNull("the shapetype's join (Word's 4)", paint("<v:shape " + AT + " type=\"#_x0000_t4\"/>").getLine().getMiter());
		assertNotNull("none stated: round (Word's 19)", paint("<v:shape " + AT + " type=\"#_x0000_t19\"/>").getLine().getRound());
		assertNotNull("the stroke's", paint("<v:rect " + AT + "><v:stroke joinstyle=\"bevel\"/></v:rect>").getLine().getBevel());
		assertFalse(paint("<v:rect " + AT + "/>").isJoinStated());
		assertTrue(paint("<v:rect " + AT + "><v:stroke joinstyle=\"round\"/></v:rect>").isJoinStated());
		assertNull(paint("<v:rect " + AT + " stroked=\"f\"/>").getLine());
		assertNull(paint("<v:rect " + AT + "><v:stroke on=\"f\"/></v:rect>").getLine());
		assertEquals("760000", paint("<v:rect " + AT + " fillcolor=\"red\" strokecolor=\"fill darken(118)\"/>").getLine().getSolidFill().getSrgbClr().getVal());
	}

	@Test
	public void dashesAreDrawingMLsPresets() throws Exception {
		String[][] table = { { "solid", "solid" }, { "shortdash", "sysDash" }, { "shortdot", "sysDot" }, { "shortdashdot", "sysDashDot" },
				{ "shortdashdotdot", "sysDashDotDot" }, { "dot", "dot" }, { "dash", "dash" }, { "longdash", "lgDash" }, { "dashdot", "dashDot" },
				{ "longdashdot", "lgDashDot" }, { "longdashdotdot", "lgDashDotDot" }, { "4 2 1 2", "sysDash" } };
		for (String[] t : table) {
			assertEquals(t[0], t[1], paint("<v:line from=\"0,0\" to=\"144pt,0\"><v:stroke dashstyle=\"" + t[0] + "\"/></v:line>").getLine()
					.getPrstDash().getVal().value());
		}
		// WordArt's custom dash stays solid (CR-083 phase 4)
		assertEquals("solid", VmlWordArt.dash("4 2 1 2"));
	}

	@Test
	public void compoundLinesAndArrowheads() throws Exception {
		String[][] cmpd = { { "thinThin", "dbl" }, { "thinThick", "thinThick" }, { "thickThin", "thickThin" }, { "thickBetweenThin", "tri" } };
		for (String[] c : cmpd) {
			assertEquals(c[0], c[1], paint("<v:rect " + AT + "><v:stroke linestyle=\"" + c[0] + "\"/></v:rect>").getLine().getCmpd().value());
		}
		assertNull(paint("<v:rect " + AT + "><v:stroke linestyle=\"single\"/></v:rect>").getLine().getCmpd());
		CTLineProperties ln = paint("<v:line from=\"0,0\" to=\"144pt,0\"><v:stroke startarrow=\"classic\" startarrowwidth=\"wide\""
				+ " startarrowlength=\"long\" endarrow=\"block\"/></v:line>").getLine();
		assertEquals("stealth", ln.getHeadEnd().getType().value());
		assertEquals("lg", ln.getHeadEnd().getW().value());
		assertEquals("lg", ln.getHeadEnd().getLen().value());
		assertEquals("triangle", ln.getTailEnd().getType().value());
		assertEquals("med", ln.getTailEnd().getW().value());
		String[][] heads = { { "oval", "oval" }, { "diamond", "diamond" }, { "open", "arrow" } };
		for (String[] h : heads) {
			assertEquals(h[0], h[1], paint("<v:line from=\"0,0\" to=\"144pt,0\"><v:stroke endarrow=\"" + h[0] + "\"/></v:line>").getLine()
					.getTailEnd().getType().value());
		}
		assertNull(paint("<v:line from=\"0,0\" to=\"144pt,0\"><v:stroke endarrow=\"none\"/></v:line>").getLine().getTailEnd());
	}

	// ------------------------------------------------------------------ shadows

	@Test
	public void shadowsAsWordDrawsThem() throws Exception {
		List<VmlPaint.Shadow> s = paint("<v:rect " + AT + "><v:shadow on=\"t\"/></v:rect>").getShadows();
		assertEquals(1, s.size());
		assertEquals("808080", s.get(0).getRgb()); // vs15-01, vs33-10
		assertEquals(2, s.get(0).getDx(), 1e-9);
		assertEquals(2, s.get(0).getDy(), 1e-9);
		s = paint("<v:rect " + AT + "><v:shadow on=\"t\" offset=\"10%,10%\"/></v:rect>").getShadows();
		assertEquals(14.4, s.get(0).getDx(), 1e-9); // vs15-04
		assertEquals(7.2, s.get(0).getDy(), 1e-9);
		s = paint("<v:rect " + AT + "><v:shadow on=\"t\" type=\"double\" color=\"#868686\" color2=\"red\" offset=\"3pt,3pt\" offset2=\"6pt,6pt\"/></v:rect>")
				.getShadows();
		assertEquals("the second first (vs15-06)", "FF0000", s.get(0).getRgb());
		assertEquals(6, s.get(0).getDx(), 1e-9);
		assertEquals("868686", s.get(1).getRgb());
		s = paint("<v:rect " + AT + "><v:shadow on=\"t\" type=\"emboss\" color=\"#868686\"/></v:rect>").getShadows();
		assertEquals("CBCBCB", s.get(0).getRgb()); // vs15-08
		assertEquals(-2, s.get(0).getDx(), 1e-9);
		assertTrue("no on: off (vs15-10)", paint("<v:rect " + AT + "><v:shadow color=\"#868686\"/></v:rect>").getShadows().isEmpty());
		VmlPaint perspective = paint("<v:rect " + AT + "><v:shadow on=\"t\" type=\"perspective\"/></v:rect>");
		assertTrue(perspective.getShadows().isEmpty());
		assertTrue(perspective.getProblems().contains(VmlPaint.SHADOW));
		assertTrue(paint("<v:rect " + AT + "><o:extrusion v:ext=\"view\" on=\"t\"/></v:rect>").getProblems().contains(VmlPaint.THREE_D));
		assertTrue(paint("<v:rect " + AT + "><o:extrusion v:ext=\"view\"/></v:rect>").getProblems().isEmpty());
	}

	// ------------------------------------------------------------------ D13: Word's shaded faces

	@Test
	public void wordsShadedFaces() throws Exception {
		assertEquals(new java.util.TreeSet<Integer>(java.util.Arrays.asList(16, 22, 53, 54, 65, 84, 96, 97, 98, 102, 103, 104, 105, 107, 108,
				189, 190, 191, 192, 193, 194, 195, 196, 197, 198, 199, 200)), new java.util.TreeSet<Integer>(VmlShades.types()));
		List<VmlShades.Face> cube = VmlShades.faces(el("<v:shape " + AT + " type=\"#_x0000_t16\"/>"), 144, 72);
		assertEquals(2, cube.size());
		assertEquals(org.docx4j.dml.STPathFillMode.LIGHTEN_LESS, cube.get(0).getOutline().getFill());
		assertEquals(org.docx4j.dml.STPathFillMode.DARKEN_LESS, cube.get(1).getOutline().getFill());
		assertFalse(cube.get(0).getOutline().isStroked());
		// the top face's corners: (0, 18) to (126, 18), (144, 0), (18, 0) at the default adj 5400 of 21600
		java.awt.geom.Rectangle2D top = cube.get(0).getOutline().getPath().getBounds2D();
		assertEquals(0, top.getMinX(), 1e-6);
		assertEquals(144, top.getMaxX(), 1e-6);
		assertEquals(18, top.getMaxY(), 1e-6);
		// the end button's icon is its own set, filled darkened in place of its fill
		List<VmlShades.Face> end = VmlShades.faces(el("<v:shape " + AT + " type=\"#_x0000_t195\"/>"), 144, 72);
		assertEquals(6, end.size());
		assertTrue(end.get(4).isSetFill());
		assertEquals(6, end.get(4).getSet());
		// a shape's own path isn't Word's type: no faces
		assertTrue(VmlShades.faces(el("<v:shape " + AT + " type=\"#_x0000_t16\" path=\"m0,0l21600,21600e\"/>"), 144, 72).isEmpty());
		assertTrue(VmlShades.faces(el("<v:rect " + AT + "/>"), 144, 72).isEmpty());
	}
}
