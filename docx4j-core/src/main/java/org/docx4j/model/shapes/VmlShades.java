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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.XmlUtils;
import org.docx4j.dml.STPathFillMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Word's shaded faces (CR-086 D13 (a), phase 0 findings section 9.2): on 27 of its built-in types (cube 16, can 22, the
 * ribbons 53, 54, 107, 108, folded corner 65, bevel 84, smiley 96, the scrolls 97, 98, the curved arrows 102 to 105,
 * the action buttons 189 to 200) Word paints, over the shape's fill, faces in its fill lightened and darkened by
 * DrawingML's four fill modes ({@code lightenLess}, {@code lighten}, {@code darkenLess}, {@code darken}), which the VML
 * shapetypes' paths don't have. docx4j holds them in {@code word-vml-shades.xml}, written from Word's drawings of each
 * type at its defaults and with each adjust value moved (phase 0's vs30 and vs31), in VML's path language on the
 * shapetype's own formulas; each face follows a set of the shape's path ({@code set}, from 0), painted after that set's
 * fill and before its stroke, as Word paints them; a face with no path is that set itself, which Word fills in the face's
 * mode in place of the shape's fill.
 *
 * @since 17.3.7
 */
public final class VmlShades {

	private static final Logger log = LoggerFactory.getLogger(VmlShades.class);

	private VmlShades() {}

	/**
	 * A shaded face: its outline (its fill mode the shade, not stroked) and the set of the shape's path it follows; or a
	 * set of the shape's own that Word fills in a mode in place of its fill ({@link #isSetFill()}).
	 */
	public static final class Face {
		private final int set;
		private final ShapeOutline outline;
		private final boolean setFill;

		Face(int set, ShapeOutline outline, boolean setFill) {
			this.set = set;
			this.outline = outline;
			this.setFill = setFill;
		}

		/**
		 * Whether this is the set itself, which Word fills in this face's mode and not with the shape's fill (the action
		 * buttons end and beginning, 195 and 196: their icons, filled sets of the shapetype, drawn darkened only)
		 */
		public boolean isSetFill() {
			return setFill;
		}

		/** The set of the shape's path (0 the first) after whose fill Word paints this face */
		public int getSet() {
			return set;
		}

		/** In points from the shape's box's top left; {@link ShapeOutline#getFill()} its mode */
		public ShapeOutline getOutline() {
			return outline;
		}
	}

	/** A face as written: the set it follows, its mode, its path */
	private static final class Written {
		final int set;
		final STPathFillMode mode;
		final String path;

		Written(int set, STPathFillMode mode, String path) {
			this.set = set;
			this.mode = mode;
			this.path = path;
		}
	}

	/**
	 * The faces Word shades the shape with, at its size; none for a shape whose type isn't one Word shades, or which has
	 * a path of its own.
	 */
	public static List<Face> faces(VmlShapes.Resolved r, double widthPt, double heightPt) {
		int spt = spt(r);
		List<Written> written = spt < 0 ? null : Holder.FACES.get(spt);
		if (written == null || written.isEmpty()) return Collections.emptyList();
		List<Face> out = new ArrayList<Face>();
		ShapeOutlines own = null;
		for (Written f : written) {
			if (f.path.isEmpty()) {
				// the set itself, in the face's mode
				if (own == null) own = r.outlines(widthPt, heightPt);
				if (own.getProblem() == null && f.set < own.getOutlines().size()) {
					out.add(new Face(f.set, new ShapeOutline(own.getOutlines().get(f.set).getPath(), f.mode, false, false), true));
				}
				continue;
			}
			ShapeOutlines o = VmlGeometry.outlines(r.definition().path(f.path), widthPt, heightPt);
			if (o.getProblem() != null) continue;
			for (ShapeOutline s : o.getOutlines()) out.add(new Face(f.set, new ShapeOutline(s.getPath(), f.mode, false, false), false));
		}
		return out;
	}

	/** The types Word shades, by number, that docx4j has faces for (for tests) */
	public static java.util.Set<Integer> types() {
		return Holder.FACES.keySet();
	}

	/**
	 * The shape's type number, where its geometry is its shapetype's: the shapetype's {@code o:spt}, else its id's
	 * number ({@code #_x0000_t16}); -1 for a shape with a path of its own, or with no shapetype.
	 */
	static int spt(VmlShapes.Resolved r) {
		if (r == null || r.getKind() != VmlShapes.Kind.SHAPE || r.getShapetype() == null) return -1;
		org.docx4j.vml.CTShape shape = r.getShape();
		if (shape.getPath() != null || r.own(org.docx4j.vml.CTPath.class) != null && r.own(org.docx4j.vml.CTPath.class).getV() != null) return -1;
		Float spt = r.getShapetype().getSpt();
		if (spt != null) return Math.round(spt);
		return VmlShapes.typeNumber(shape.getType());
	}

	private static final class Holder {
		static final Map<Integer, List<Written>> FACES = read("org/docx4j/model/shapes/word-vml-shades.xml");

		private static Map<Integer, List<Written>> read(String resource) {
			Map<Integer, List<Written>> out = new HashMap<Integer, List<Written>>();
			try (java.io.InputStream is = org.docx4j.utils.ResourceUtils.getResource(resource)) {
				org.w3c.dom.Document dom = XmlUtils.getNewDocumentBuilder().parse(is);
				org.w3c.dom.NodeList shades = dom.getDocumentElement().getElementsByTagName("shade");
				for (int i = 0; i < shades.getLength(); i++) {
					org.w3c.dom.Element shade = (org.w3c.dom.Element) shades.item(i);
					int spt = Integer.parseInt(shade.getAttribute("spt"));
					List<Written> faces = new ArrayList<Written>();
					org.w3c.dom.NodeList fs = shade.getElementsByTagName("face");
					for (int j = 0; j < fs.getLength(); j++) {
						org.w3c.dom.Element f = (org.w3c.dom.Element) fs.item(j);
						String set = f.getAttribute("set");
						faces.add(new Written(set.isEmpty() ? 0 : Integer.parseInt(set), STPathFillMode.fromValue(f.getAttribute("mode")),
								f.getAttribute("path")));
					}
					out.put(spt, Collections.unmodifiableList(faces));
				}
			} catch (Exception e) {
				log.warn("Word's shaded faces couldn't be read from " + resource + ": " + e);
			}
			return Collections.unmodifiableMap(out);
		}
	}
}
