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

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.vml.CTGroup;
import org.docx4j.wml.Pict;
import org.junit.Test;

import jakarta.xml.bind.JAXBElement;

/**
 * {@link VmlGroup}: a VML group's members where Word draws them (CR-086 phase 4; Word's drawings of vs18 are
 * docx4j-chart-render's VmlShapeRendererTest).
 */
public class VmlGroupTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\"";

	private static final double E = 1e-9;

	/** The w:pict's group's members, the group w by h with this turn and these flips */
	private static VmlGroup.Members members(String group, double w, double h, double rotation, boolean flipH, boolean flipV)
			throws Exception {
		Object doc = XmlUtils.unmarshalString("<w:document " + NS + "><w:body><w:p><w:r><w:pict>" + group
				+ "</w:pict></w:r></w:p></w:body></w:document>");
		Pict pict = (Pict) XmlUtils.unwrap(((org.docx4j.wml.R) ((org.docx4j.wml.P) ((org.docx4j.wml.Document) doc).getBody()
				.getContent().get(0)).getContent().get(0)).getContent().get(0));
		for (Object a : pict.getAnyAndAny()) {
			Object v = a instanceof JAXBElement ? ((JAXBElement<?>) a).getValue() : a;
			if (v instanceof CTGroup) return VmlGroup.members((CTGroup) v, w, h, rotation, flipH, flipV, doc, null);
		}
		throw new AssertionError("no group");
	}

	private static String rect(String style) {
		return "<v:rect style=\"position:absolute;" + style + "\"/>";
	}

	private static void box(VmlGroup.Member m, double x, double y, double w, double h) {
		Rectangle2D.Double b = m.getBox();
		assertEquals("x", x, b.x, E);
		assertEquals("y", y, b.y, E);
		assertEquals("w", w, b.width, E);
		assertEquals("h", h, b.height, E);
	}

	/** vs18-01, -02, -03: through coordsize and coordorigin, in document order */
	@Test
	public void membersMapThroughTheGroupsCoordinates() throws Exception {
		List<VmlGroup.Member> m = members("<v:group coordsize=\"1000,500\">" + rect("left:100;top:100;width:400;height:300")
				+ "<v:oval style=\"position:absolute;left:500;top:100;width:400;height:300\"/></v:group>", 200, 100, 0, false, false).getMembers();
		assertEquals(2, m.size());
		box(m.get(0), 20, 20, 80, 60);
		box(m.get(1), 100, 20, 80, 60);
		assertTrue(m.get(1).getElement() instanceof org.docx4j.vml.CTOval);
		box(members("<v:group coordorigin=\"1000,1000\" coordsize=\"1000,500\">" + rect("left:1100;top:1100;width:400;height:300")
				+ "</v:group>", 200, 100, 0, false, false).getMembers().get(0), 20, 20, 80, 60);
		box(members("<v:group coordsize=\"2000,500\">" + rect("left:1100;top:100;width:800;height:300") + "</v:group>", 200, 100, 0,
				false, false).getMembers().get(0), 110, 20, 80, 60);
		// no coordsize: 1,000 square (Part 4)
		box(members("<v:group>" + rect("left:500;top:500;width:500;height:250") + "</v:group>", 200, 100, 0, false, false)
				.getMembers().get(0), 100, 50, 100, 25);
	}

	/** vs18-09: a group in a group, mapped in turn */
	@Test
	public void aNestedGroupIsMappedInTurn() throws Exception {
		VmlGroup.Members ms = members("<v:group coordsize=\"1000,500\">" + rect("left:100;top:100;width:300;height:300")
				+ "<v:group style=\"position:absolute;left:500;top:0;width:500;height:500\" coordsize=\"100,100\">"
				+ rect("left:10;top:10;width:80;height:40") + "</v:group></v:group>", 200, 100, 0, false, false);
		box(ms.getMembers().get(0), 20, 20, 60, 60);
		box(ms.getMembers().get(1), 110, 10, 80, 40);
		assertEquals(1, ms.getMembers().get(0).getDepth());
		assertEquals(2, ms.getMembers().get(1).getDepth());
	}

	/** vs18-05, -06: a member's own turn about its centre; the group's moves its centre about the group's and adds */
	@Test
	public void turnsCompose() throws Exception {
		String g = "<v:group coordsize=\"1000,500\">" + rect("left:100;top:100;width:400;height:300;rotation:30") + "</v:group>";
		VmlGroup.Member own = members(g, 200, 100, 0, false, false).getMembers().get(0);
		box(own, 20, 20, 80, 60);
		assertEquals(30, own.getRotation(), E);
		VmlGroup.Member turned = members(g.replace(";rotation:30", ""), 200, 100, 30, false, false).getMembers().get(0);
		// the centre (60, 50) turned 30 about (100, 50): (100 - 40 cos 30, 50 - 40 sin 30)
		box(turned, 100 - 40 * Math.cos(Math.toRadians(30)) - 40, 50 - 20 - 30, 80, 60);
		assertEquals(30, turned.getRotation(), E);
		assertEquals(60, members(g, 200, 100, 30, false, false).getMembers().get(0).getRotation(), E);
	}

	/**
	 * Every member's turn and flips, as one transform of its box, is the group's after the member's own (VML turns, then
	 * mirrors: vs19-13), for each of the group's and the member's flips and both turns
	 */
	@Test
	public void aMembersTransformIsItsGroupsAfterItsOwn() throws Exception {
		String[] flips = { "", "x", "y", "x y" };
		for (String gf : flips) {
			for (String mf : flips) {
				for (double gr : new double[] { 0, 30, 250 }) {
					for (double mr : new double[] { 0, 45 }) {
						String g = "<v:group coordsize=\"1000,500\">" + rect("left:100;top:100;width:400;height:300;rotation:" + mr
								+ (mf.isEmpty() ? "" : ";flip:" + mf)) + "</v:group>";
						VmlGroup.Member m = members(g, 200, 100, gr, gf.contains("x"), gf.contains("y")).getMembers().get(0);
						AffineTransform expected = turn(100, 50, gr, gf.contains("x"), gf.contains("y"));
						expected.concatenate(turn(60, 50, mr, mf.contains("x"), mf.contains("y")));
						Rectangle2D.Double b = m.getBox();
						AffineTransform actual = turn(b.getCenterX(), b.getCenterY(), m.getRotation(), m.isFlipH(), m.isFlipV());
						actual.translate(b.x - 20, b.y - 20); // the member's unturned box, (20, 20) 80 by 60, to its place
						for (double[] p : new double[][] { { 20, 20 }, { 100, 20 }, { 100, 80 }, { 20, 80 } }) {
							Point2D e = expected.transform(new Point2D.Double(p[0], p[1]), null);
							Point2D a = actual.transform(new Point2D.Double(p[0], p[1]), null);
							String at = "group " + gr + " " + gf + ", member " + mr + " " + mf + ": " + p[0] + "," + p[1];
							assertEquals(at, e.getX(), a.getX(), 1e-6);
							assertEquals(at, e.getY(), a.getY(), 1e-6);
						}
					}
				}
			}
		}
	}

	/** Turned, then mirrored, about (cx, cy) */
	private static AffineTransform turn(double cx, double cy, double degrees, boolean flipH, boolean flipV) {
		AffineTransform t = new AffineTransform();
		t.translate(cx, cy);
		t.scale(flipH ? -1 : 1, flipV ? -1 : 1);
		t.rotate(Math.toRadians(degrees));
		t.translate(-cx, -cy);
		return t;
	}

	/** vs18-07: the group's flip:x mirrors its member across the group's centre */
	@Test
	public void aGroupsFlipMirrorsTheWhole() throws Exception {
		VmlGroup.Member m = members("<v:group coordsize=\"1000,500\">" + rect("left:100;top:100;width:400;height:300") + "</v:group>",
				200, 100, 0, true, false).getMembers().get(0);
		box(m, 100, 20, 80, 60);
		assertTrue(m.isFlipH());
		assertFalse(m.isFlipV());
	}

	/** vs18-04: a v:line's from and to are in the group's coordinates; its box is their bounds, the outline mapped into it */
	@Test
	public void aLinesPointsAreInTheGroupsCoordinates() throws Exception {
		VmlGroup.Member line = members("<v:group coordsize=\"1000,500\"><v:line style=\"position:absolute\" from=\"0,0\" to=\"1000,500\"/>"
				+ "</v:group>", 200, 100, 0, false, false).getMembers().get(0);
		box(line, 0, 0, 200, 100);
		ShapeOutlines o = line.getResolved().outlines(0, 0);
		Rectangle2D b = line.getGeometry().createTransformedShape(o.getOutlines().get(0).getPath()).getBounds2D();
		assertEquals(0, b.getX(), 1e-6);
		assertEquals(0, b.getY(), 1e-6);
		assertEquals(200, b.getWidth(), 1e-6);
		assertEquals(100, b.getHeight(), 1e-6);
		// from its position, and with an origin
		VmlGroup.Member moved = members("<v:group coordorigin=\"-100,0\" coordsize=\"1000,500\">"
				+ "<v:polyline style=\"position:absolute;left:100;top:50\" points=\"0,0,100,100,200,0\"/></v:group>", 200, 100, 0, false, false)
				.getMembers().get(0);
		box(moved, 40, 10, 40, 20);
		// a box element has no map: it is drawn at its box's size
		assertNull(members("<v:group>" + rect("left:0;top:0;width:10;height:10") + "</v:group>", 10, 10, 0, false, false).getMembers()
				.get(0).getGeometry());
	}

	/** vs18-08: the group's fillcolor isn't its members' (they are read as themselves) */
	@Test
	public void aGroupsFillIsntInherited() throws Exception {
		VmlGroup.Member m = members("<v:group fillcolor=\"red\" coordsize=\"1000,500\">" + rect("left:100;top:100;width:400;height:300")
				+ "</v:group>", 200, 100, 0, false, false).getMembers().get(0);
		assertNull(m.getResolved().getFillcolor());
	}

	/** D8: 16 groups deep are walked; past that the rest isn't, and is reported */
	@Test
	public void sixteenGroupsDeep() throws Exception {
		VmlGroup.Members at = members(nest(16), 100, 100, 0, false, false);
		assertEquals(1, at.getMembers().size());
		assertEquals(16, at.getMembers().get(0).getDepth());
		assertTrue(at.getProblems().isEmpty());
		VmlGroup.Members past = members(nest(17), 100, 100, 0, false, false);
		assertTrue(past.getMembers().isEmpty());
		assertEquals(1, past.getProblems().size());
		assertEquals(ShapeOutlines.OVER_LIMIT, past.getProblems().get(0));
		// the survey's deepest is 56: bounded, not a stack's depth
		assertEquals(ShapeOutlines.OVER_LIMIT, members(nest(100), 100, 100, 0, false, false).getProblems().get(0));
	}

	/** A rectangle n groups deep, each group the whole of its parent */
	private static String nest(int n) {
		StringBuilder s = new StringBuilder("<v:group coordsize=\"100,100\">");
		for (int i = 1; i < n; i++) s.append("<v:group style=\"position:absolute;left:0;top:0;width:100;height:100\" coordsize=\"100,100\">");
		s.append(rect("left:10;top:10;width:10;height:10"));
		for (int i = 0; i < n; i++) s.append("</v:group>");
		return s.toString();
	}

	@Test
	public void rotationReadsDegreesAndFd() {
		assertEquals(30, VmlGroup.rotation("30"), E);
		assertEquals(30, VmlGroup.rotation("1966080fd"), E);
		assertEquals(0, VmlGroup.rotation("x"), E);
		assertEquals(0, VmlGroup.rotation(null), E);
		assertEquals(0, VmlGroup.rotation("NaN"), E);
	}
}
