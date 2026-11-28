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
package org.docx4j.chart.render.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.docx4j.XmlUtils;
import org.docx4j.dml.Theme;
import org.docx4j.dml.diagram.CTColorTransform;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.docx4j.dml.diagram.CTStyleDefinition;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.ThemeColors;
import org.docx4j.model.diagram.DiagramRef;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.ThemePart;
import org.docx4j.openpackaging.parts.DrawingML.DiagramColorsPart;
import org.docx4j.openpackaging.parts.DrawingML.DiagramDataPart;
import org.docx4j.openpackaging.parts.DrawingML.DiagramLayoutPart;
import org.docx4j.openpackaging.parts.DrawingML.DiagramStylePart;
import org.junit.Test;

/**
 * A SmartArt diagram with no drawing cache is laid out from its own layout definition where the engine reproduces
 * its layout (CR-082 phase 4, findings §13.29), and drawn as Word's cache of it would be; on another layout, it is its
 * text as a list (D1). The fixture is ChristopherVR/ooxml's Basic Block List (smartart/README.md), with Word's cache.
 */
public class CachelessSmartArtTest {

	private static final String DGM = "http://schemas.openxmlformats.org/drawingml/2006/diagram";
	private static final String A = "http://schemas.openxmlformats.org/drawingml/2006/main";
	private static final long CX = 8255000, CY = 5080000;

	private static Map<String, String> deck() throws Exception {
		Map<String, String> out = new HashMap<>();
		try (InputStream in = CachelessSmartArtTest.class.getResourceAsStream("/smartart/basic-block-list--hier5.pptx");
				ZipInputStream z = new ZipInputStream(in)) {
			for (ZipEntry e; (e = z.getNextEntry()) != null;) {
				if (e.getName().endsWith(".xml")) {
					ByteArrayOutputStream b = new ByteArrayOutputStream();
					z.transferTo(b);
					out.put(e.getName(), new String(b.toByteArray(), StandardCharsets.UTF_8));
				}
			}
		}
		return out;
	}

	private static Object xml(String s) throws Exception {
		return XmlUtils.unwrap(XmlUtils.unmarshalString(s));
	}

	/** The deck's diagram in a docx, with no cache (its data's dataModelExt taken out), on the given layout id. */
	private static DiagramRef diagram(Map<String, String> deck, String layoutId) throws Exception {
		return diagram(deck, layoutId, null);
	}

	/**
	 * With {@code staleText}, Word's cache is kept and the data's "Node One" changed to it: a stale cache (D4); else no
	 * cache.
	 */
	private static DiagramRef diagram(Map<String, String> deck, String layoutId, String staleText) throws Exception {
		return diagram(deck, layoutId, staleText, null, null);
	}

	/**
	 * As above; {@code dataXml} and {@code drawingXml}, where given, in place of the deck's data and cache (the data's
	 * cache relationship id written as {@code RELID}).
	 */
	private static DiagramRef diagram(Map<String, String> deck, String layoutId, String staleText, String dataXml,
			String drawingXml) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		Part main = pkg.getMainDocumentPart();
		ThemePart theme = new ThemePart(new PartName("/word/theme/theme1.xml"));
		theme.setJaxbElement((Theme) xml(deck.get("ppt/theme/theme1.xml")));
		main.addTargetPart(theme);
		DiagramDataPart data = new DiagramDataPart(new PartName("/word/diagrams/data1.xml"));
		boolean cached = staleText != null || drawingXml != null;
		if (dataXml == null) {
			dataXml = deck.get("ppt/diagrams/data1.xml");
		}
		if (!cached) {
			dataXml = dataXml.replaceAll("(?s)<dgm:extLst><a:ext uri=\"http://schemas.microsoft.com/office/drawing/2008/diagram\">.*?</dgm:extLst>", "");
		} else {
			org.docx4j.openpackaging.parts.DrawingML.DiagramDrawingPart drawing = new org.docx4j.openpackaging.parts.DrawingML.DiagramDrawingPart(
					new PartName("/word/diagrams/drawing1.xml"));
			drawing.setJaxbElement((CTDrawing) xml(drawingXml != null ? drawingXml : deck.get("ppt/diagrams/drawing1.xml")));
			String id = main.addTargetPart(drawing).getId();
			dataXml = dataXml.replace("RELID", id).replaceAll("relId=\"[^\"]*\"", "relId=\"" + id + "\"");
			if (staleText != null) {
				dataXml = dataXml.replace("<a:t>Node One</a:t>", "<a:t>" + staleText + "</a:t>");
			}
		}
		data.setJaxbElement((CTDataModel) xml(dataXml));
		DiagramLayoutPart layout = new DiagramLayoutPart(new PartName("/word/diagrams/layout1.xml"));
		CTDiagramDefinition def = (CTDiagramDefinition) xml(deck.get("ppt/diagrams/layout1.xml"));
		if (layoutId != null) {
			def.setUniqueId(layoutId);
		}
		layout.setJaxbElement(def);
		DiagramStylePart style = new DiagramStylePart(new PartName("/word/diagrams/quickStyle1.xml"));
		style.setJaxbElement((CTStyleDefinition) xml(deck.get("ppt/diagrams/quickStyle1.xml")));
		DiagramColorsPart colours = new DiagramColorsPart(new PartName("/word/diagrams/colors1.xml"));
		colours.setJaxbElement((CTColorTransform) xml(deck.get("ppt/diagrams/colors1.xml")));
		String inline = "<wp:inline xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\">"
				+ "<wp:extent cx=\"" + CX + "\" cy=\"" + CY + "\"/><wp:docPr id=\"1\" name=\"Diagram 1\"/>"
				+ "<a:graphic xmlns:a=\"" + A + "\"><a:graphicData uri=\"" + DGM + "\">"
				+ "<dgm:relIds xmlns:dgm=\"" + DGM + "\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
				+ " r:dm=\"" + main.addTargetPart(data).getId() + "\" r:lo=\"" + main.addTargetPart(layout).getId() + "\" r:qs=\""
				+ main.addTargetPart(style).getId() + "\" r:cs=\"" + main.addTargetPart(colours).getId() + "\"/>"
				+ "</a:graphicData></a:graphic></wp:inline>";
		DiagramRef ref = DiagramRef.of(main, XmlUtils.unmarshalString(inline));
		assertNotNull(ref);
		assertEquals(cached ? null : DiagramRef.NO_CACHE, ref.getMissing());
		return ref;
	}

	private static ThemeColors theme(Map<String, String> deck) throws Exception {
		return ThemeColors.of((Theme) xml(deck.get("ppt/theme/theme1.xml")));
	}

	@Test
	public void aDiagramWithNoCacheOnAListedLayoutIsDrawnAsWordsCacheIs() throws Exception {
		Map<String, String> deck = deck();
		ThemeColors theme = theme(deck);
		ShapeRenderer.Drawn word = ShapeRenderer.drawDiagram((CTDrawing) xml(deck.get("ppt/diagrams/drawing1.xml")),
				ChartFonts.of((Theme) xml(deck.get("ppt/theme/theme1.xml")), null), theme, CX, CY, relId -> null);
		ShapeRenderer.Drawn laid = SmartArt.draw(diagram(deck, null), theme, "test");
		assertNotNull(laid);
		List<ShapeRenderer.Placed> w = word.getChildren(), l = laid.getChildren();
		assertEquals(w.size(), l.size());
		for (int i = 0; i < w.size(); i++) {
			java.awt.geom.Rectangle2D.Double a = w.get(i).getBox(), b = l.get(i).getBox();
			// Word's cache to the EMU, the engine's points truncated to it: within 1/12700 pt
			assertEquals("x " + i, a.x, b.x, 1e-3);
			assertEquals("y " + i, a.y, b.y, 1e-3);
			assertEquals("w " + i, a.width, b.width, 1e-3);
			assertEquals("h " + i, a.height, b.height, 1e-3);
		}
	}

	/**
	 * A cache part named and there, but unreadable (not well-formed, or no entry in the package: its part holds no
	 * content), beside a data part that reads: laid out as a diagram with no cache, as Word does it silently (round
	 * cr089-brk1, s03 and s04: Word's PDF the intact diagram's, its save the cache it had).  Until 17.3.8 it was
	 * render.smartart.broken, its extent empty.  CR-089 U7.
	 */
	@Test
	public void aCacheThatCantBeReadIsLaidOutAsWordDoes() throws Exception {
		Map<String, String> deck = deck();
		ThemeColors theme = theme(deck);
		DiagramRef ref = diagram(deck, null, null, null, deck.get("ppt/diagrams/drawing1.xml"));
		ref.getDrawingPart().setJaxbElement((CTDrawing) null);
		assertNull(ref.getDrawing());
		assertNull("the part is there, its content not", ref.getMissing());
		ShapeRenderer.Drawn word = ShapeRenderer.drawDiagram((CTDrawing) xml(deck.get("ppt/diagrams/drawing1.xml")),
				ChartFonts.of((Theme) xml(deck.get("ppt/theme/theme1.xml")), null), theme, CX, CY, relId -> null);
		ShapeRenderer.Drawn laid = SmartArt.draw(ref, theme, "test");
		assertNotNull(laid);
		assertEquals(word.getChildren().size(), laid.getChildren().size());
		for (int i = 0; i < word.getChildren().size(); i++) {
			java.awt.geom.Rectangle2D.Double a = word.getChildren().get(i).getBox(), b = laid.getChildren().get(i).getBox();
			assertEquals("x " + i, a.x, b.x, 1e-3);
			assertEquals("y " + i, a.y, b.y, 1e-3);
		}
	}

	/**
	 * A data part named but unreadable: not drawn, render.smartart.broken, a good cache beside it or not; Word offers to
	 * repair such a document (round cr089-brk1, s01).  CR-089 U7.
	 */
	@Test
	public void aDataPartThatCantBeReadIsNotDrawn() throws Exception {
		Map<String, String> deck = deck();
		DiagramRef ref = diagram(deck, null, null, null, deck.get("ppt/diagrams/drawing1.xml"));
		ref.getDataPart().setJaxbElement((CTDataModel) null);
		assertNull(SmartArt.draw(ref, theme(deck), "test"));
	}

	/** The text the drawing shows, as its SVG's */
	private static String text(ShapeRenderer.Drawn d) {
		return SvgWriter.toSvg(d.getDrawing()).getDocumentElement().getTextContent();
	}

	@Test
	public void aStaleCacheOnAListedLayoutIsLaidOutAfreshAsWordDoes() throws Exception {
		// D4: the data's text isn't in the cache; Word lays the diagram out again at open (phase 0's sa40)
		Map<String, String> deck = deck();
		ThemeColors theme = theme(deck);
		ShapeRenderer.Drawn d = SmartArt.draw(diagram(deck, null, "Changed in the data"), theme, "test");
		assertNotNull(d);
		String t = text(d);
		org.junit.Assert.assertTrue(t, t.contains("Changed"));
		org.junit.Assert.assertFalse(t, t.contains("Node One"));
	}

	@Test
	public void aStaleCacheOnAnotherLayoutIsDrawnAsItIsOrLeftEmpty() throws Exception {
		Map<String, String> deck = deck();
		ThemeColors theme = theme(deck);
		String unlisted = "urn:example.com/not/a/listed/layout";
		ShapeRenderer.Drawn d = SmartArt.draw(diagram(deck, unlisted, "Changed in the data"), theme, "test");
		assertNotNull(d);
		org.junit.Assert.assertTrue(text(d).contains("Node One"));
		String before = org.docx4j.Docx4jProperties.getProperty(SmartArt.CACHE_PROPERTY);
		org.docx4j.Docx4jProperties.setProperty(SmartArt.CACHE_PROPERTY, " Ignore");
		try {
			org.junit.Assert.assertNull(SmartArt.draw(diagram(deck, unlisted, "Changed in the data"), theme, "test"));
			// a cache that isn't stale is drawn whatever the property says
			assertNotNull(SmartArt.draw(diagram(deck, unlisted, "Node One"), theme, "test"));
		} finally {
			if (before == null) {
				org.docx4j.Docx4jProperties.getProperties().remove(SmartArt.CACHE_PROPERTY);
			} else {
				org.docx4j.Docx4jProperties.setProperty(SmartArt.CACHE_PROPERTY, before);
			}
		}
	}

	/** Word's cache with every shape taken out: an empty shape tree */
	private static String emptied(Map<String, String> deck) {
		return deck.get("ppt/diagrams/drawing1.xml").replaceAll("(?s)<dsp:sp\\b.*?</dsp:sp>", "");
	}

	@Test
	public void aCacheHoldingNoShapeIsNoCache() throws Exception {
		// 8 of the load survey's 9 stale diagrams: an empty shape tree beside a full data model; laid out where listed,
		// else the text as a list, as a diagram with no cache is
		Map<String, String> deck = deck();
		ThemeColors theme = theme(deck);
		ShapeRenderer.Drawn laid = SmartArt.draw(diagram(deck, null, null, null, emptied(deck)), theme, "test");
		ShapeRenderer.Drawn fresh = SmartArt.draw(diagram(deck, null), theme, "test");
		assertEquals(fresh.getChildren().size(), laid.getChildren().size());
		org.junit.Assert.assertTrue(text(laid).contains("Node One"));
		ShapeRenderer.Drawn list = SmartArt.draw(diagram(deck, "urn:example.com/not/a/listed/layout", null, null, emptied(deck)), theme, "test");
		org.junit.Assert.assertTrue(text(list).contains("Node One"));
	}

	@Test
	public void aStaleCacheBesideDataWithNoNodeIsDrawnAsNothing() throws Exception {
		// phase 0's sa41: the data has no node, the cache three shapes; Word draws nothing. The cache's shapes name no
		// point of the data (D4's model-id half)
		Map<String, String> deck = deck();
		ThemeColors theme = theme(deck);
		String data = "<dgm:dataModel xmlns:dgm=\"" + DGM + "\" xmlns:a=\"" + A + "\"><dgm:ptLst>"
				+ "<dgm:pt modelId=\"{00000000-0000-0000-0000-000000000001}\" type=\"doc\"><dgm:prSet/><dgm:spPr/></dgm:pt>"
				+ "</dgm:ptLst><dgm:cxnLst/><dgm:bg/><dgm:whole/><dgm:extLst><a:ext uri=\"http://schemas.microsoft.com/office/drawing/2008/diagram\">"
				+ "<dsp:dataModelExt xmlns:dsp=\"http://schemas.microsoft.com/office/drawing/2008/diagram\" relId=\"RELID\" minVer=\"" + DGM + "\"/>"
				+ "</a:ext></dgm:extLst></dgm:dataModel>";
		org.junit.Assert.assertNull(SmartArt.draw(diagram(deck, null, null, data, deck.get("ppt/diagrams/drawing1.xml")), theme, "test"));
	}

	@Test
	public void aDiagramWithNoCacheAndNoNodeIsDrawnAsNothing() throws Exception {
		// phase 6: the load survey's cacheless org charts whose data holds a doc point alone; Word's save of each writes an
		// empty cache, and draws nothing. Not the text list's empty drawing, nor a gap (render.smartart.no_node, at info)
		Map<String, String> deck = deck();
		ThemeColors theme = theme(deck);
		String data = "<dgm:dataModel xmlns:dgm=\"" + DGM + "\" xmlns:a=\"" + A + "\"><dgm:ptLst>"
				+ "<dgm:pt modelId=\"{00000000-0000-0000-0000-000000000001}\" type=\"doc\"><dgm:prSet/><dgm:spPr/></dgm:pt>"
				+ "</dgm:ptLst><dgm:cxnLst/><dgm:bg/><dgm:whole/></dgm:dataModel>";
		org.junit.Assert.assertNull(SmartArt.draw(diagram(deck, null, null, data, null), theme, "test"));
		org.junit.Assert.assertNull(SmartArt.draw(diagram(deck, "urn:example.com/not/a/listed/layout", null, data, null), theme, "test"));
	}

	/** What a group's walk is handed for a diagram (CR-082 phase 6): the drawings painted, in order */
	private static java.util.List<org.docx4j.dml.diagram2008.CTDrawing> painted(DiagramRef ref, ThemeColors theme, boolean[] drawn) {
		java.util.List<org.docx4j.dml.diagram2008.CTDrawing> out = new java.util.ArrayList<>();
		drawn[0] = SmartArt.diagrams(ref.getHost(), theme, "test").draw(ref.getRelIds(), CX, CY, (drawing, fonts, pictures) -> {
			assertNotNull(fonts);
			assertNotNull(pictures);
			out.add(drawing);
		});
		return out;
	}

	@Test
	public void aDiagramInAGroupIsResolvedAsOnePlacedByAnAnchorIs() throws Exception {
		// phase 6: a group's, a canvas's or a locked canvas's diagram is drawn from what draw() would draw, through the
		// group's walk: its cache; with none, the engine's where its layout is listed; else not drawn (no list in a
		// group); with no node, nothing, as Word draws it
		Map<String, String> deck = deck();
		ThemeColors theme = theme(deck);
		boolean[] drawn = new boolean[1];
		DiagramRef cached = diagram(deck, null, null, null, deck.get("ppt/diagrams/drawing1.xml"));
		java.util.List<org.docx4j.dml.diagram2008.CTDrawing> p = painted(cached, theme, drawn);
		org.junit.Assert.assertTrue(drawn[0]);
		assertEquals(1, p.size());
		org.junit.Assert.assertSame(cached.getDrawing(), p.get(0));

		p = painted(diagram(deck, null), theme, drawn);
		org.junit.Assert.assertTrue(drawn[0]);
		assertEquals(1, p.size());
		assertEquals(SmartArt.draw(diagram(deck, null), theme, "test").getChildren().size(), p.get(0).getSpTree().getSpOrGrpSp().size());

		p = painted(diagram(deck, "urn:example.com/not/a/listed/layout"), theme, drawn);
		org.junit.Assert.assertFalse(drawn[0]);
		org.junit.Assert.assertTrue(p.isEmpty());

		String noNode = "<dgm:dataModel xmlns:dgm=\"" + DGM + "\" xmlns:a=\"" + A + "\"><dgm:ptLst>"
				+ "<dgm:pt modelId=\"{00000000-0000-0000-0000-000000000001}\" type=\"doc\"><dgm:prSet/><dgm:spPr/></dgm:pt>"
				+ "</dgm:ptLst><dgm:cxnLst/><dgm:bg/><dgm:whole/></dgm:dataModel>";
		p = painted(diagram(deck, null, null, noNode, null), theme, drawn);
		org.junit.Assert.assertTrue(drawn[0]);
		org.junit.Assert.assertTrue(p.isEmpty());
	}

	@Test
	public void aDiagramWithNoCacheOnAnotherLayoutIsItsTextAsAList() throws Exception {
		Map<String, String> deck = deck();
		ThemeColors theme = theme(deck);
		ShapeRenderer.Drawn list = SmartArt.draw(diagram(deck, "urn:example.com/not/a/listed/layout"), theme, "test");
		ShapeRenderer.Drawn laid = SmartArt.draw(diagram(deck, null), theme, "test");
		assertNotNull(list);
		assertNotEquals(laid.getChildren().size(), list.getChildren().size());
	}

	/** The deck's data with a hand edit: a custScaleX on its first point's prSet, as a resize in Word writes */
	private static String handEdited(Map<String, String> deck) {
		return deck.get("ppt/diagrams/data1.xml").replaceFirst("<dgm:prSet(?=[\\s/>])", "<dgm:prSet custScaleX=\"120000\"");
	}

	/** Basic Process: listed only for a diagram with no hand edit (phase 8 findings §9) */
	private static final String UNEDITED_ONLY = "urn:microsoft.com/office/officeart/2005/8/layout/process1";

	@Test
	public void aLayoutListedForUneditedDiagramsIsLaidOutOnlyWhereNoPointCarriesAHandEdit() throws Exception {
		Map<String, String> deck = deck();
		ThemeColors theme = theme(deck);
		ShapeRenderer.Drawn laid = SmartArt.draw(diagram(deck, null), theme, "test");
		ShapeRenderer.Drawn unedited = SmartArt.draw(diagram(deck, UNEDITED_ONLY), theme, "test");
		ShapeRenderer.Drawn edited = SmartArt.draw(diagram(deck, UNEDITED_ONLY, null, handEdited(deck), null), theme, "test");
		// the layout definition run is the deck's own, under the second tier's id
		assertEquals(laid.getChildren().size(), unedited.getChildren().size());
		assertNotNull(edited);
		assertNotEquals(laid.getChildren().size(), edited.getChildren().size());
		// a layout of the first tier is laid out hand-edited or not
		assertEquals(laid.getChildren().size(), SmartArt.draw(diagram(deck, null, null, handEdited(deck), null), theme, "test").getChildren().size());
	}

	@Test
	public void aCacheIsWrittenForAHandEditedDiagramOnALayoutListedForUneditedOnlyOnTheCallersWord() throws Exception {
		Map<String, String> deck = deck();
		String why = SmartArt.writeCache(diagram(deck, UNEDITED_ONLY, null, handEdited(deck), null), false, false);
		assertNotNull(why);
		org.junit.Assert.assertTrue(why, why.contains("only with no hand edit") && why.contains("custScaleX"));
		assertEquals(null, SmartArt.writeCache(diagram(deck, UNEDITED_ONLY), false, true));
		assertEquals(null, SmartArt.writeCache(diagram(deck, UNEDITED_ONLY, null, handEdited(deck), null), true, true));
	}
}
