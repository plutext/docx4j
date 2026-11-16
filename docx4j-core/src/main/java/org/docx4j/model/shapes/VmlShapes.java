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
import java.util.function.Function;

import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.vml.CTArc;
import org.docx4j.vml.CTCurve;
import org.docx4j.vml.CTF;
import org.docx4j.vml.CTFormulas;
import org.docx4j.vml.CTGroup;
import org.docx4j.vml.CTImage;
import org.docx4j.vml.CTLine;
import org.docx4j.vml.CTOval;
import org.docx4j.vml.CTPath;
import org.docx4j.vml.CTPolyLine;
import org.docx4j.vml.CTRect;
import org.docx4j.vml.CTRoundRect;
import org.docx4j.vml.CTShape;
import org.docx4j.vml.CTShapetype;
import org.docx4j.vml.CTTextPath;
import org.docx4j.vml.STTrueFalse;
import org.docx4j.vml.VmlShapeElements;
import org.jvnet.jaxb.lang.Child;

import jakarta.xml.bind.JAXBElement;

/**
 * A VML shape read with its shapetype (CR-083 phase 4): the shapetype found by the shape's {@code type} among those in
 * its part, and each attribute the shape doesn't give taken from the shapetype, one attribute at a time, as Word reads
 * its own watermark (whose text path has {@code on} and {@code fitshape} on the shapetype and {@code string} and
 * {@code style} on the shape: phase 4 findings §1.3). The placement properties of {@code style} are the shape's own
 * (Part 4 §19.1.2.23 lists those a shape doesn't take from its shapetype), so {@link Resolved#getStyle()} is the
 * shape's.
 * <p>
 * Word writes a shapetype once in a part, in the first {@code w:pict} that uses it, later ones carrying only the
 * {@code type}; a group holds its own. So a part's shapetypes are indexed whole, groups included ({@link Index}). A
 * {@code type} that resolves to nothing leaves the shape with no shapetype, which draws nothing where the shapetype held
 * the path, as in Word (phase 0's wv20-41). Word reads a part in order: a shape's shapetype is the last of its id
 * before it, and one only after it doesn't count (cr083-phase4b's wv49-05 and -06; two before it, the second:
 * cr083-phase4's wv43-07).
 * <p>
 * Every VML shape element resolves (CR-086 phase 1): a {@code v:shape} as above, and the preset elements
 * ({@code v:rect}, {@code v:roundrect}, {@code v:oval}, {@code v:line}, {@code v:polyline}, {@code v:arc},
 * {@code v:curve}, {@code v:image}), which have no shapetype, by a path written from their own attributes, as Word draws
 * them (CR-086 phase 0 findings section 1.2). {@link Resolved#outlines(double, double)} is the geometry of any of them.
 *
 * @since 17.3.7
 */
public final class VmlShapes {

	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(VmlShapes.class);

	private VmlShapes() {}

	/**
	 * A part's shapetypes by id and its shapes, each numbered in the part's order, and the ids looked for and not found
	 * since it was built.
	 */
	public static final class Index {
		private final Map<String, List<Object[]>> byId = new HashMap<String, List<Object[]>>();
		private final Map<CTShape, Integer> shapes = new java.util.IdentityHashMap<CTShape, Integer>();
		private final Map<String, Integer> shapesByKey = new HashMap<String, Integer>();
		private final java.util.Set<String> misses = new java.util.HashSet<String>();
		private int order;

		private Index() {}

		/** The shapetypes in a part's content (its JAXB root: a {@code w:document}, {@code w:hdr}, {@code w:ftr}, ...). */
		public static Index of(Object root) {
			Index index = new Index();
			new TraversalUtil(root, new TraversalUtil.CallbackImpl() {
				@Override
				public List<Object> apply(Object o) {
					Object u = XmlUtils.unwrap(o);
					if (u instanceof CTShapetype) index.add((CTShapetype) u);
					else if (u instanceof CTShape) index.shape((CTShape) u);
					else if (u instanceof CTGroup) index.group((CTGroup) u, 0);
					return null;
				}
			});
			return index;
		}

		private void add(CTShapetype t) {
			int at = order++;
			String id = t.getVmlId();
			if (id != null) byId.computeIfAbsent(id, k -> new ArrayList<Object[]>()).add(new Object[] { at, t });
		}

		private void shape(CTShape s) {
			if (shapes.containsKey(s)) return;
			int at = order++;
			shapes.put(s, at);
			shapesByKey.putIfAbsent(key(s), at);
		}

		/** A group's shapetypes and shapes, and its groups' (TraversalUtil doesn't enter a group). */
		private void group(CTGroup g, int depth) {
			if (depth > 64) return;
			for (JAXBElement<?> j : g.getPathOrFormulasOrHandles()) {
				Object u = j.getValue();
				if (u instanceof CTShapetype) add((CTShapetype) u);
				else if (u instanceof CTShape) shape((CTShape) u);
				else if (u instanceof CTGroup) group((CTGroup) u, depth + 1);
			}
		}

		/** A shape copied out of the part (the XSLT's routes unmarshal their node) is found by these. */
		private static String key(CTShape s) {
			return s.getVmlId() + '\u0000' + s.getSpid() + '\u0000' + s.getType() + '\u0000' + s.getStyle();
		}

		/** The last shapetype a {@code type} names ({@code #_x0000_t136}) in the part, or null. */
		public CTShapetype get(String type) {
			return get(type, null);
		}

		/**
		 * The shapetype a shape's {@code type} names: the last of its id before the shape in the part, as Word reads it
		 * (one only after it doesn't count: cr083-phase4b's wv49-05, -06); for a shape not in the part, the last.
		 */
		public CTShapetype get(String type, CTShape shape) {
			if (type == null) return null;
			String id = type.startsWith("#") ? type.substring(1) : type;
			List<Object[]> all = byId.get(id);
			if (all == null) return null;
			Integer at = shape == null ? null : shapes.get(shape);
			if (at == null && shape != null) at = shapesByKey.get(key(shape));
			if (at == null) return (CTShapetype) all.get(all.size() - 1)[1];
			CTShapetype found = null;
			for (Object[] t : all) {
				if ((Integer) t[0] > at) break;
				found = (CTShapetype) t[1];
			}
			return found;
		}
	}

	/** The topmost object above the shape by its parents: its part's root, where its parents are set. */
	public static Object root(Object o) {
		Object at = o;
		for (int i = 0; i < 10000 && at instanceof Child; i++) {
			Object up = ((Child) at).getParent();
			if (up == null) break;
			at = up;
		}
		return at;
	}

	/**
	 * The shape with its shapetype, the part's shapetypes indexed afresh: for a single shape. A conversion passes its
	 * own cache ({@link #resolve(CTShape, Object, Map)}).
	 *
	 * @param root the part's content (its JAXB root), or null to find it from the shape's parents
	 */
	public static Resolved resolve(CTShape shape, Object root) {
		return resolve(shape, root, null);
	}

	/**
	 * The shape with its shapetype.
	 *
	 * @param root the part's content (its JAXB root), or null to find it from the shape's parents
	 * @param cache the conversion's indexes by root, which live as long as it does (a static cache held every converted
	 *        document: its index's shapetypes lead back to their root by their parents); null for none
	 */
	public static Resolved resolve(CTShape shape, Object root, Map<Object, Index> cache) {
		return resolve((VmlShapeElements) shape, root, cache);
	}

	/**
	 * Any VML shape element with its shapetype, where it is a {@code v:shape}; a preset element ({@code v:rect},
	 * {@code v:line}, ...) has none, and its geometry is its own attributes' ({@link Resolved#outlines(double, double)}).
	 * A {@code v:group} or another element that isn't a shape resolves to {@link Kind#OTHER}, with no geometry.
	 *
	 * @param root the part's content (its JAXB root), or null to find it from the element's parents
	 * @param cache the conversion's indexes by root (as {@link #resolve(CTShape, Object, Map)}); null for none
	 */
	public static Resolved resolve(VmlShapeElements element, Object root, Map<Object, Index> cache) {
		if (!(element instanceof CTShape)) return new Resolved(element, null);
		CTShape shape = (CTShape) element;
		if (root == null) root = root(shape);
		CTShapetype type = null;
		String ref = shape.getType();
		if (ref != null && root != null) {
			Index index = cache == null ? null : cache.get(root);
			if (index == null) {
				index = Index.of(root);
				if (cache != null) cache.put(root, index);
			}
			type = index.get(ref, shape);
			if ((type == null && !index.misses.contains(ref)) || (type != null && root(type) != root)) {
				// a shapetype added since the part was indexed, or one no longer in it: indexed again, once a miss
				Index again = Index.of(root);
				if (cache != null) cache.put(root, again);
				type = again.get(ref, shape);
				if (type == null) again.misses.add(ref);
			}
		}
		if (type == null && ref != null) type = builtIn(ref);
		return new Resolved(shape, type);
	}

	/** Word's own id for a built-in shapetype: {@code #_x0000_t} and the type's number */
	private static final java.util.regex.Pattern BUILT_IN_ID = java.util.regex.Pattern.compile("#?_x0000_t(\\d{1,4})");

	/**
	 * Word's built-in definition of the shapetype a shape names, where no {@code v:shapetype} of that id comes before it
	 * in its part: Word draws such a shape by its built-in type (CR-083 D33; cr083-phase7: an undefined
	 * {@code #_x0000_t136} drawn as with Word's 136 written before it, 144 and 154 each as its own), and so for every
	 * type Word has (CR-086 D2: phase 0's vs12 and vs30, each of the 140 types Word writes drawn by Word with no
	 * shapetype in the package as with its own). docx4j has Word's definitions of the legacy WordArt types 136 to 175
	 * ({@code word-wordart-shapetypes.xml}) and of the 140 other types Word writes, with nine Word draws but never writes,
	 * written from its drawings ({@code word-vml-shapetypes.xml}); any other id resolves to nothing, as one that isn't
	 * Word's form does in Word ({@code #_x0000_t9136}, {@code #_x0000_t9999}: nothing drawn).
	 *
	 * @return the definition, shared and never to be changed; null for none
	 */
	public static CTShapetype builtIn(String ref) {
		java.util.regex.Matcher m = ref == null ? null : BUILT_IN_ID.matcher(ref.trim());
		if (m == null || !m.matches()) return null;
		return BuiltIns.TYPES.get(Integer.valueOf(m.group(1)));
	}

	/** Word's built-in shapetypes, read once */
	private static final class BuiltIns {
		static final Map<Integer, CTShapetype> TYPES = read("org/docx4j/model/shapes/word-wordart-shapetypes.xml",
				"org/docx4j/model/shapes/word-vml-shapetypes.xml");

		private static Map<Integer, CTShapetype> read(String... resources) {
			Map<Integer, CTShapetype> out = new HashMap<Integer, CTShapetype>();
			for (String resource : resources) read(resource, out);
			return Collections.unmodifiableMap(out);
		}

		private static void read(String resource, Map<Integer, CTShapetype> out) {
			try (java.io.InputStream is = org.docx4j.utils.ResourceUtils.getResource(resource)) {
				org.w3c.dom.Document dom = XmlUtils.getNewDocumentBuilder().parse(is);
				for (org.w3c.dom.Node n = dom.getDocumentElement().getFirstChild(); n != null; n = n.getNextSibling()) {
					if (!(n instanceof org.w3c.dom.Element) || !"shapetype".equals(n.getLocalName())) continue;
					Object o = XmlUtils.unwrap(XmlUtils.unmarshal(n, org.docx4j.jaxb.Context.jc, CTShapetype.class));
					if (!(o instanceof CTShapetype)) continue;
					java.util.regex.Matcher m = BUILT_IN_ID.matcher(String.valueOf(((CTShapetype) o).getVmlId()));
					if (m.matches()) out.put(Integer.valueOf(m.group(1)), (CTShapetype) o);
				}
			} catch (Exception e) {
				log.warn("Word's built-in shapetypes couldn't be read from " + resource + ": " + e);
			}
		}
	}

	/**
	 * The name of a VML shape type number ({@code o:spt}, the NNN of {@code #_x0000_tNNN}) in the MSOSPT enumeration of
	 * [MS-ODRAW] section 2.4.24 ({@code msosptRectangle} for 1), for reports (CR-086 D2 (c)); null for a number it hasn't.
	 */
	public static String typeName(int spt) {
		return Names.BY_NUMBER.get(spt);
	}

	/** The type number of Word's form of a shapetype id ({@code #_x0000_t5}: 5), or -1. */
	public static int typeNumber(String ref) {
		java.util.regex.Matcher m = ref == null ? null : BUILT_IN_ID.matcher(ref.trim());
		return m != null && m.matches() ? Integer.parseInt(m.group(1)) : -1;
	}

	/** [MS-ODRAW]'s MSOSPT names, read once */
	private static final class Names {
		static final Map<Integer, String> BY_NUMBER = read("org/docx4j/model/shapes/msospt-names.tsv");

		private static Map<Integer, String> read(String resource) {
			Map<Integer, String> out = new HashMap<Integer, String>();
			try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(
					org.docx4j.utils.ResourceUtils.getResource(resource), java.nio.charset.StandardCharsets.UTF_8))) {
				for (String line; (line = r.readLine()) != null; ) {
					if (line.startsWith("#") || line.isEmpty()) continue;
					String[] f = line.split("\t");
					out.put(Integer.valueOf(f[0]), f[1]);
				}
			} catch (Exception e) {
				log.warn("The MSOSPT names couldn't be read from " + resource + ": " + e);
			}
			return Collections.unmodifiableMap(out);
		}
	}

	/** The built-in types docx4j has Word's definition of, by number (for tests and reports). */
	public static java.util.Set<Integer> builtInTypes() {
		return BuiltIns.TYPES.keySet();
	}

	/** What kind of element a {@link Resolved} is: its geometry comes from that. */
	public enum Kind {
		/** {@code v:shape}: its own path, else its shapetype's, else Word's built-in type */
		SHAPE,
		/** {@code v:rect}: its box */
		RECT,
		/** {@code v:roundrect}: its box, the corners {@code arcsize} of the shorter side */
		ROUNDRECT,
		/** {@code v:oval}: the ellipse in its box */
		OVAL,
		/** {@code v:line}: {@code from} to {@code to} */
		LINE,
		/** {@code v:polyline}: its {@code points} */
		POLYLINE,
		/** {@code v:arc}: an arc of the ellipse in its box */
		ARC,
		/** {@code v:curve}: one cubic */
		CURVE,
		/** {@code v:image}: its box */
		IMAGE,
		/** not a shape ({@code v:group}, ...): no geometry */
		OTHER;

		static Kind of(Object e) {
			if (e instanceof CTShape) return SHAPE;
			if (e instanceof CTRect) return RECT;
			if (e instanceof CTRoundRect) return ROUNDRECT;
			if (e instanceof CTOval) return OVAL;
			if (e instanceof CTLine) return LINE;
			if (e instanceof CTPolyLine) return POLYLINE;
			if (e instanceof CTArc) return ARC;
			if (e instanceof CTCurve) return CURVE;
			if (e instanceof CTImage) return IMAGE;
			return OTHER;
		}
	}

	/**
	 * The attributes every shape element has, read from whichever element it is: the generated classes share no interface
	 * for them.
	 */
	private static final class Attrs {
		final Function<Object, STTrueFalse> filled, stroked;
		final Function<Object, String> strokeweight, fillcolor, strokecolor, style;

		@SuppressWarnings("unchecked")
		<E> Attrs(Class<E> c, Function<E, STTrueFalse> filled, Function<E, STTrueFalse> stroked, Function<E, String> strokeweight,
				Function<E, String> fillcolor, Function<E, String> strokecolor, Function<E, String> style) {
			this.filled = o -> filled.apply((E) o);
			this.stroked = o -> stroked.apply((E) o);
			this.strokeweight = o -> strokeweight.apply((E) o);
			this.fillcolor = o -> fillcolor.apply((E) o);
			this.strokecolor = o -> strokecolor.apply((E) o);
			this.style = o -> style.apply((E) o);
		}

		static final Map<Class<?>, Attrs> BY_CLASS = new HashMap<Class<?>, Attrs>();
		static {
			BY_CLASS.put(CTShape.class, new Attrs(CTShape.class, CTShape::getFilled, CTShape::getStroked, CTShape::getStrokeweight,
					CTShape::getFillcolor, CTShape::getStrokecolor, CTShape::getStyle));
			BY_CLASS.put(CTRect.class, new Attrs(CTRect.class, CTRect::getFilled, CTRect::getStroked, CTRect::getStrokeweight,
					CTRect::getFillcolor, CTRect::getStrokecolor, CTRect::getStyle));
			BY_CLASS.put(CTRoundRect.class, new Attrs(CTRoundRect.class, CTRoundRect::getFilled, CTRoundRect::getStroked,
					CTRoundRect::getStrokeweight, CTRoundRect::getFillcolor, CTRoundRect::getStrokecolor, CTRoundRect::getStyle));
			BY_CLASS.put(CTOval.class, new Attrs(CTOval.class, CTOval::getFilled, CTOval::getStroked, CTOval::getStrokeweight,
					CTOval::getFillcolor, CTOval::getStrokecolor, CTOval::getStyle));
			BY_CLASS.put(CTLine.class, new Attrs(CTLine.class, CTLine::getFilled, CTLine::getStroked, CTLine::getStrokeweight,
					CTLine::getFillcolor, CTLine::getStrokecolor, CTLine::getStyle));
			BY_CLASS.put(CTPolyLine.class, new Attrs(CTPolyLine.class, CTPolyLine::getFilled, CTPolyLine::getStroked,
					CTPolyLine::getStrokeweight, CTPolyLine::getFillcolor, CTPolyLine::getStrokecolor, CTPolyLine::getStyle));
			BY_CLASS.put(CTArc.class, new Attrs(CTArc.class, CTArc::getFilled, CTArc::getStroked, CTArc::getStrokeweight,
					CTArc::getFillcolor, CTArc::getStrokecolor, CTArc::getStyle));
			BY_CLASS.put(CTCurve.class, new Attrs(CTCurve.class, CTCurve::getFilled, CTCurve::getStroked, CTCurve::getStrokeweight,
					CTCurve::getFillcolor, CTCurve::getStrokecolor, CTCurve::getStyle));
			BY_CLASS.put(CTImage.class, new Attrs(CTImage.class, CTImage::getFilled, CTImage::getStroked, CTImage::getStrokeweight,
					CTImage::getFillcolor, CTImage::getStrokecolor, CTImage::getStyle));
		}

		/** Null for an element that isn't a shape. */
		static Attrs of(Object e) {
			return e == null ? null : BY_CLASS.get(e.getClass());
		}
	}

	/** A shape and its shapetype (or none), read attribute by attribute. */
	public static final class Resolved {
		private final VmlShapeElements element;
		private final CTShape shape;
		private final CTShapetype type;
		private final Kind kind;
		private final Attrs attrs;

		Resolved(VmlShapeElements element, CTShapetype type) {
			this.element = element;
			this.shape = element instanceof CTShape ? (CTShape) element : null;
			this.type = type;
			this.kind = Kind.of(element);
			this.attrs = Attrs.of(element);
		}

		/** The {@code v:shape}; null for another element ({@link #getElement()}). */
		public CTShape getShape() {
			return shape;
		}

		/** The element: a {@code v:shape}, {@code v:rect}, {@code v:line}, ... */
		public VmlShapeElements getElement() {
			return element;
		}

		public Kind getKind() {
			return kind;
		}

		/** The shapetype, or null where the {@code type} is absent or resolves to nothing. */
		public CTShapetype getShapetype() {
			return type;
		}

		/** The element's child of this kind ({@code v:textpath}, {@code v:fill}, ...), or null. */
		public <E> E own(Class<E> kind) {
			return first(element.getEGShapeElements(), kind);
		}

		/** The shapetype's child of this kind, or null. */
		public <E> E inherited(Class<E> kind) {
			return type == null ? null : first(type.getEGShapeElements(), kind);
		}

		/** Whether the shape or its shapetype has a child of this kind. */
		public boolean has(Class<?> kind) {
			return own(kind) != null || inherited(kind) != null;
		}

		/**
		 * Whether it is a picture: a {@code v:image}, or a {@code v:imagedata} that names one ({@link #namesPicture}).
		 * A {@code v:imagedata} naming none (an {@code embosscolor} alone, beside an emboss shadow) leaves the element a
		 * shape, drawn as one (CR-086 findings 14.3).
		 *
		 * @since 17.3.7
		 */
		public boolean hasPicture() {
			if (kind == Kind.IMAGE) return true;
			return namesPicture(own(org.docx4j.vml.CTImageData.class)) || namesPicture(inherited(org.docx4j.vml.CTImageData.class));
		}

		/** An attribute of a child element: the shape's child's if it gives it, else the shapetype's child's. */
		public <E, T> T child(Class<E> kind, Function<E, T> attribute) {
			E o = own(kind);
			T v = o == null ? null : attribute.apply(o);
			if (v != null) return v;
			E t = inherited(kind);
			return t == null ? null : attribute.apply(t);
		}

		/** An attribute of the {@code v:shape}, else its shapetype's; null for another element. */
		public <T> T attribute(Function<CTShape, T> own, Function<CTShapetype, T> inherited) {
			T v = shape == null ? null : own.apply(shape);
			if (v != null) return v;
			return type == null ? null : inherited.apply(type);
		}

		/** An attribute every shape element has: the element's, else (a {@code v:shape}'s) its shapetype's. */
		private <T> T common(Function<Attrs, Function<Object, T>> which, Function<CTShapetype, T> inherited) {
			T v = attrs == null ? null : which.apply(attrs).apply(element);
			if (v != null) return v;
			return type == null ? null : inherited.apply(type);
		}

		/** {@code fillcolor}, the element's or its shapetype's; null for none (VML's white). */
		public String getFillcolor() {
			return common(a -> a.fillcolor, CTShapetype::getFillcolor);
		}

		/** {@code strokecolor}, the element's or its shapetype's; null for none (VML's black). */
		public String getStrokecolor() {
			return common(a -> a.strokecolor, CTShapetype::getStrokecolor);
		}

		/**
		 * The adjust values, the shape's over its shapetype's, each held to its handle's range ({@code xrange},
		 * {@code yrange}), as Word evaluates them (cr083-phase4's wv42-49: 136's adj of 23313 drawn as 14971)
		 */
		public Integer[] getAdj() {
			Integer[] adj = VmlGeometry.adj(VmlGeometry.adj(shape == null ? null : shape.getAdj()),
					type == null ? null : VmlGeometry.adj(type.getAdj()));
			org.docx4j.vml.CTHandles hs = own(org.docx4j.vml.CTHandles.class);
			if (hs == null) hs = inherited(org.docx4j.vml.CTHandles.class);
			if (hs == null) return adj;
			for (org.docx4j.vml.CTH h : hs.getH()) {
				String pos = h.getPosition();
				if (pos == null || h.getPolar() != null) continue;
				String[] xy = pos.split(",", -1);
				for (int axis = 0; axis < 2 && axis < xy.length; axis++) {
					String ref = xy[axis].trim();
					String range = axis == 0 ? h.getXrange() : h.getYrange();
					if (!ref.startsWith("#") || range == null) continue;
					try {
						int n = Integer.parseInt(ref.substring(1));
						String[] r = range.split(",");
						long lo = Math.round(Double.parseDouble(r[0].trim())), hi = Math.round(Double.parseDouble(r[1].trim()));
						if (n < adj.length && adj[n] != null && lo <= hi) adj[n] = (int) Math.max(lo, Math.min(hi, adj[n]));
					} catch (RuntimeException e) {
						// a range Word wrote otherwise: as given
					}
				}
			}
			return adj;
		}

		/**
		 * The path: the shape's {@code path}, else its {@code v:path}'s {@code v}, else the shapetype's likewise; null for
		 * a preset element, whose path is its attributes' ({@link #definition()}).
		 */
		public String getPath() {
			String own = getOwnPath();
			if (own != null || shape == null) return own;
			if (type == null) return null;
			if (type.getPath() != null) return type.getPath();
			CTPath tp = inherited(CTPath.class);
			return tp == null ? null : tp.getV();
		}

		/** The {@code v:shape}'s own path ({@code path}, else its {@code v:path}'s {@code v}), or null. */
		private String getOwnPath() {
			if (shape == null) return null;
			if (shape.getPath() != null) return shape.getPath();
			CTPath p = own(CTPath.class);
			return p == null ? null : p.getV();
		}

		/** The formulas: the shape's {@code v:formulas} if it has one, else the shapetype's. */
		public List<String> getFormulas() {
			CTFormulas f = own(CTFormulas.class);
			if (f == null) f = inherited(CTFormulas.class);
			if (f == null) return Collections.emptyList();
			List<String> out = new ArrayList<String>();
			for (CTF eqn : f.getF()) out.add(eqn.getEqn());
			return out;
		}

		public String getCoordsize() {
			return attribute(CTShape::getCoordsize, CTShapetype::getCoordsize);
		}

		public String getCoordorigin() {
			return attribute(CTShape::getCoordorigin, CTShapetype::getCoordorigin);
		}

		/** The element's own style: placement isn't inherited. */
		public String getStyle() {
			return attrs == null ? null : attrs.style.apply(element);
		}

		/**
		 * Whether this is WordArt: it has a text path with text, which is {@code on}, on a {@code v:path} that says
		 * {@code textpathok}, each merged from the shape and its shapetype and each false by default, as VML has them
		 * (CR-083 D31). Word keeps to those defaults: on cr083-phase4's wv43-11 ({@code on="f"}), -12
		 * ({@code textpathok="f"}) and -05 (no shapetype, so no {@code textpathok}) it draws no text, and on all 371
		 * others of the probes' VML WordArt both are true (phase 7 findings section 5.1). A shape that isn't WordArt
		 * isn't drawn here; one that is draws its geometry's text, and one with no path draws nothing.
		 */
		public boolean isTextPath() {
			if (!has(CTTextPath.class)) return false;
			String s = child(CTTextPath.class, CTTextPath::getString);
			if (s == null || s.isEmpty()) return false;
			return isTrue(child(CTTextPath.class, CTTextPath::getOn)) && isTrue(child(CTPath.class, CTPath::getTextpathok));
		}

		/**
		 * The geometry's definition, for {@link VmlGeometry}: a {@code v:shape}'s path, formulas and coordinate space; a
		 * preset element's path written from its attributes (CR-086 phase 1).
		 */
		public VmlGeometry.Definition definition() {
			if (kind != Kind.SHAPE) return VmlPresets.definition(this);
			VmlGeometry.Definition d = new VmlGeometry.Definition().path(getPath()).formulas(getFormulas()).adj(getAdj())
					.coordsize(getCoordsize()).coordorigin(getCoordorigin())
					.textboxrect(child(CTPath.class, CTPath::getTextboxrect)).limo(child(CTPath.class, CTPath::getLimo))
					.paint(isFilled(), isStroked(), strokeWeightPt()).textPath(isTextPath());
			// a shape's own path: its own coordsize, else 1,000 where it has no type (Word's reading: vs11-22, vs33-01) and
			// 21,600 where it has one (vs33-02, -03: a shapetype's coordsize isn't applied to the shape's own path)
			if (getOwnPath() != null) {
				d.coordsize(shape.getCoordsize()).coordorigin(shape.getCoordorigin());
				if (shape.getType() == null) d.defaultCoordsize(1000);
			}
			return d;
		}

		/**
		 * Whether the element has a geometry to draw: a {@code v:shape} with a path of its own or its shapetype's (Word's
		 * built-in included), a {@code v:line} with a {@code from} or {@code to}, a {@code v:polyline} with points, and
		 * the box elements always.
		 */
		public boolean hasGeometry() {
			switch (kind) {
			case SHAPE: {
				String p = getPath();
				return p != null && !p.trim().isEmpty();
			}
			case LINE: return ((CTLine) element).getFrom() != null || ((CTLine) element).getTo() != null;
			case POLYLINE: {
				String p = ((CTPolyLine) element).getPoints();
				return p != null && !p.trim().isEmpty();
			}
			case OTHER: return false;
			default: return true;
			}
		}

		/**
		 * The element's geometry at its box's size, in points from the box's top left (from the shape's position, for a
		 * {@code v:line}, {@code v:polyline} or {@code v:curve}, whose points are offsets from it). One with no geometry
		 * ({@link #hasGeometry()}) has no outlines and {@link ShapeOutlines#VML_NO_GEOMETRY}: Word draws nothing.
		 */
		public ShapeOutlines outlines(double widthPt, double heightPt) {
			if (!hasGeometry()) return ShapeOutlines.none(ShapeOutlines.VML_NO_GEOMETRY, noGeometry());
			return VmlGeometry.outlines(definition(), widthPt, heightPt);
		}

		private String noGeometry() {
			switch (kind) {
			case SHAPE:
				String t = shape.getType();
				if (t == null) return "a v:shape with no path and no type";
				String name = typeName(typeNumber(t));
				return "a v:shape of type " + t + (name == null ? "" : " (" + name + ")")
						+ " with no path, whose type names no shapetype in its part nor one of Word's docx4j has";
			case LINE: return "a v:line with no from and no to";
			case POLYLINE: return "a v:polyline with no points";
			default: return "a " + element.getClass().getSimpleName() + ", not a shape";
			}
		}

		/** {@code filled}, by default true; a {@code v:line} never (vs13-40). */
		public boolean isFilled() {
			if (kind == Kind.LINE || kind == Kind.OTHER) return false;
			STTrueFalse f = common(a -> a.filled, CTShapetype::getFilled);
			if (f != null && !isTrue(f)) return false;
			org.docx4j.vml.STTrueFalse on = child(org.docx4j.vml.CTFill.class, org.docx4j.vml.CTFill::getOn);
			return on == null || isTrue(on);
		}

		/** {@code stroked}, by default true. */
		public boolean isStroked() {
			if (kind == Kind.OTHER) return false;
			STTrueFalse s = common(a -> a.stroked, CTShapetype::getStroked);
			if (s != null && !isTrue(s)) return false;
			org.docx4j.vml.STTrueFalse on = child(org.docx4j.vml.CTStroke.class, org.docx4j.vml.CTStroke::getOn);
			return on == null || isTrue(on);
		}

		/**
		 * The stroke's weight in points, as given: {@code v:stroke weight}, else {@code strokeweight}, else 0.75 pt (VML's
		 * 1 px); a bare number EMU ({@link VmlShapes#strokeWeight(String, double)}). Word draws a line thinner than
		 * {@link VmlShapes#THINNEST_LINE} at that width, and sets a text box's text in by half this one.
		 */
		public double strokeWeightPt() {
			String w = child(org.docx4j.vml.CTStroke.class, org.docx4j.vml.CTStroke::getWeight);
			if (w == null) w = common(a -> a.strokeweight, CTShapetype::getStrokeweight);
			return VmlShapes.strokeWeight(w, 0.75);
		}
	}

	private static <E> E first(List<JAXBElement<?>> children, Class<E> kind) {
		if (children == null) return null;
		for (JAXBElement<?> j : children) {
			Object u = j.getValue();
			if (kind.isInstance(u)) return kind.cast(u);
		}
		return null;
	}

	/**
	 * Whether a {@code v:imagedata} names a picture: its {@code r:id}, {@code o:relid}, {@code r:pict}, {@code r:href},
	 * {@code src} or {@code o:href}. The XSLTs' test is the same: {@code v:imagedata[@r:id or @o:relid or @r:pict or
	 * @r:href or @src or @o:href]}.
	 *
	 * @param d null for none
	 * @since 17.3.7
	 */
	public static boolean namesPicture(org.docx4j.vml.CTImageData d) {
		if (d == null) return false;
		for (String v : new String[] { d.getId(), d.getRelid(), d.getPict(), d.getHref(), d.getSrc(), d.getOhref() }) {
			if (v != null && !v.trim().isEmpty()) return true;
		}
		return false;
	}

	/** {@code t} or {@code true}. */
	public static boolean isTrue(org.docx4j.vml.STTrueFalse v) {
		return v == org.docx4j.vml.STTrueFalse.T || v == org.docx4j.vml.STTrueFalse.TRUE;
	}

	/**
	 * The thinnest line Word draws, in points: a stroke weight under it is drawn at it (CR-086 phase 0 findings section
	 * 2.2: bare weights "2", "99" and "100", EMU, each drawn 0.24 pt wide).
	 */
	public static final double THINNEST_LINE = 0.24;

	/**
	 * A stroke weight ({@code strokeweight}, {@code v:stroke weight}) in points: a length with a unit as
	 * {@link #length(String, double)} reads it, and a bare number EMU, 12,700 to the point, as Word reads one (CR-086 D11,
	 * phase 0 findings section 2.2: "12700" drawn 1 pt, "25400" 2 pt, and a text box's text set in by half the EMU
	 * weight). A bare length in {@code style} is pixels: that is {@link #length(String, double)}'s. The default for null,
	 * for what can't be read, and for a negative weight.
	 */
	public static double strokeWeight(String s, double dflt) {
		if (s == null) return dflt;
		String t = s.trim();
		if (t.isEmpty()) return dflt;
		double pt;
		if (t.matches("[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?")) {
			try {
				pt = Double.parseDouble(t) / 12700;
			} catch (NumberFormatException e) {
				return dflt;
			}
		} else {
			pt = length(t, Double.NaN);
		}
		return Double.isFinite(pt) && pt >= 0 ? pt : dflt;
	}

	/**
	 * A VML length in points: a number with a unit ({@code pt}, {@code in}, {@code cm}, {@code mm}, {@code pc},
	 * {@code px} at 96 an inch, {@code emu}), or none: pixels, as Part 4 says and as Word reads a bare length in
	 * {@code style} (CR-086 phase 0's vs33-06: {@code width:144;height:72} drawn 108 by 54 pt). A stroke weight is read
	 * otherwise ({@link #strokeWeight(String, double)}). The default for null or what can't be read.
	 */
	public static double length(String s, double dflt) {
		if (s == null) return dflt;
		String t = s.trim().toLowerCase(java.util.Locale.ROOT);
		if (t.isEmpty()) return dflt;
		double scale;
		String n;
		if (t.endsWith("pt")) { scale = 1; n = t.substring(0, t.length() - 2); }
		else if (t.endsWith("in")) { scale = 72; n = t.substring(0, t.length() - 2); }
		else if (t.endsWith("cm")) { scale = 72 / 2.54; n = t.substring(0, t.length() - 2); }
		else if (t.endsWith("mm")) { scale = 72 / 25.4; n = t.substring(0, t.length() - 2); }
		else if (t.endsWith("pc")) { scale = 12; n = t.substring(0, t.length() - 2); }
		else if (t.endsWith("px")) { scale = 0.75; n = t.substring(0, t.length() - 2); }
		else if (t.endsWith("emu")) { scale = 1 / 12700.0; n = t.substring(0, t.length() - 3); }
		else { scale = 0.75; n = t; }
		try {
			double v = Double.parseDouble(n.trim()) * scale;
			return Double.isFinite(v) ? v : dflt;
		} catch (NumberFormatException e) {
			return dflt;
		}
	}
}
