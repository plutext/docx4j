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
package org.docx4j.chart.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.chart.render.api.Drawing;
import org.docx4j.chart.render.api.ShapeRenderer;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.jaxb.Context;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.ThemeColors;
import org.junit.Test;

/**
 * CR-082 phase 2: a SmartArt shape's text body, laid out as its paths that the gallery ({@link DiagramTextTest})
 * never takes: runs of one style drawn as one text, a line break, a word wider than its line, a surrogate pair in
 * such a word, a list style's {@code buNone} under a paragraph's own {@code buAutoNum}, a level out of range,
 * {@code vert}; and a diagram with no cache drawn as a list (D1) with no document point, or too long for its extent.
 */
public class DiagramTextBodyTest {

	private static final String A = "http://schemas.openxmlformats.org/drawingml/2006/main";
	private static final String DSP = "http://schemas.microsoft.com/office/drawing/2008/diagram";
	private static final String DGM = "http://schemas.openxmlformats.org/drawingml/2006/diagram";

	private static final ChartFonts FONTS = ChartFonts.of((org.docx4j.dml.Theme) null, null);

	/** One shape, 200 x 100pt, its text body as given (bodyPr's attributes, lstStyle, paragraphs) in a txXfrm of its box */
	private static List<Drawing.Text> texts(String bodyPr, String lstStyle, String paras, int widthPt) throws Exception {
		String box = "<a:off x=\"0\" y=\"0\"/><a:ext cx=\"" + widthPt * 12700 + "\" cy=\"1270000\"/>";
		String xml = "<dsp:drawing xmlns:dsp=\"" + DSP + "\" xmlns:a=\"" + A + "\"><dsp:spTree><dsp:nvGrpSpPr><dsp:cNvPr id=\"0\" name=\"\"/>"
				+ "<dsp:cNvGrpSpPr/></dsp:nvGrpSpPr><dsp:grpSpPr/><dsp:sp modelId=\"{1}\"><dsp:nvSpPr><dsp:cNvPr id=\"0\" name=\"\"/><dsp:cNvSpPr/>"
				+ "</dsp:nvSpPr><dsp:spPr><a:xfrm>" + box + "</a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:noFill/></dsp:spPr>"
				+ "<dsp:txBody><a:bodyPr " + bodyPr + "/>" + lstStyle + paras + "</dsp:txBody><dsp:txXfrm>" + box + "</dsp:txXfrm></dsp:sp>"
				+ "</dsp:spTree></dsp:drawing>";
		CTDrawing d = (CTDrawing) XmlUtils.unwrap(XmlUtils.unmarshalString(xml, Context.jc, CTDrawing.class));
		ShapeRenderer.Drawn drawn = ShapeRenderer.drawDiagram(d, FONTS, ThemeColors.of((org.docx4j.dml.Theme) null), widthPt * 12700L, 1270000, null);
		List<Drawing.Text> out = new ArrayList<Drawing.Text>();
		for (Object o : drawn.getDrawing().getItems()) if (o instanceof Drawing.Text) out.add((Drawing.Text) o);
		return out;
	}

	private static String run(String t) {
		return "<a:r><a:rPr lang=\"en-US\" sz=\"1200\"/><a:t>" + t + "</a:t></a:r>";
	}

	@Test
	public void runsOfOneStyleAreOneTextAndALineBreakStartsALine() throws Exception {
		List<Drawing.Text> ts = texts("", "", "<a:p>" + run("Hello ") + run("world") + "<a:br><a:rPr lang=\"en-US\" sz=\"1200\"/></a:br>" + run("again")
				+ "</a:p>", 200);
		assertEquals(2, ts.size());
		assertEquals("Hello world", ts.get(0).getText());
		assertEquals("again", ts.get(1).getText());
		assertTrue(ts.get(1).getBaseline() > ts.get(0).getBaseline());
	}

	@Test
	public void aWordWiderThanItsLineIsBrokenAtTheEdge() throws Exception {
		List<Drawing.Text> ts = texts("lIns=\"0\" rIns=\"0\"", "", "<a:p>" + run("Supercalifragilisticexpialidocious") + "</a:p>", 40);
		assertTrue(ts.size() > 2);
		StringBuilder all = new StringBuilder();
		for (Drawing.Text t : ts) {
			all.append(t.getText());
			assertTrue(t.getText() + " " + t.getWidth(), t.getWidth() <= 40 + 1e-6);
		}
		assertEquals("Supercalifragilisticexpialidocious", all.toString());
	}

	@Test
	public void aSurrogatePairIsNeverSplit() throws Exception {
		StringBuilder word = new StringBuilder();
		for (int i = 0; i < 12; i++) word.appendCodePoint(0x1D400 + i); // mathematical bold capitals, astral
		List<Drawing.Text> ts = texts("lIns=\"0\" rIns=\"0\"", "", "<a:p>" + run(word.toString()) + "</a:p>", 20);
		StringBuilder all = new StringBuilder();
		for (Drawing.Text t : ts) {
			String s = t.getText();
			assertFalse(s, Character.isLowSurrogate(s.charAt(0)) || Character.isHighSurrogate(s.charAt(s.length() - 1)));
			all.append(s);
		}
		assertEquals(word.toString(), all.toString());
	}

	/**
	 * CR-082 phase 5 findings §20 (Word's round cr082-rulewalk8, rw23-punct): a word's trailing punctuation hangs past
	 * the right margin. The gallery's label ("Beta has a noticeably longer label than the others") in a box its last
	 * line just fills breaks the same way with ".", ",", ":", ";", "!", "?" or ")" appended, the punctuation hanging:
	 * the same lines, the line centred with its punctuation (Word's PDF: the line's centre is the bare line's), and the
	 * measure reports no overflow and the same block (so the fit is the bare label's). A mark that isn't trailing
	 * counts as before.
	 */
	@Test
	public void trailingPunctuationHangsPastTheMargin() throws Exception {
		String label = "Beta has a noticeably longer label than the others";
		String ctr = "<a:pPr algn=\"ctr\"/>";
		// the box: as wide as the bare label's last line, rounded up (its room under a point, less than any mark's width)
		List<Drawing.Text> one = texts("lIns=\"0\" rIns=\"0\"", "", "<a:p>" + ctr + run("than the others") + "</a:p>", 500);
		assertEquals(1, one.size());
		double lineW = one.get(0).getWidth();
		int box = (int) Math.ceil(lineW - 1e-6);
		List<Drawing.Text> bare = texts("lIns=\"0\" rIns=\"0\"", "", "<a:p>" + ctr + run(label) + "</a:p>", box);
		assertEquals("than the others", bare.get(bare.size() - 1).getText());
		double[] bareM = measure(ctr + run(label), box);
		assertEquals(0, bareM[1], 0);
		for (String p : new String[] { ".", ",", ":", ";", "!", "?", ")" }) {
			List<Drawing.Text> ts = texts("lIns=\"0\" rIns=\"0\"", "", "<a:p>" + ctr + run(label + p) + "</a:p>", box);
			assertEquals(p, bare.size(), ts.size());
			Drawing.Text last = ts.get(ts.size() - 1), bareLast = bare.get(bare.size() - 1);
			assertEquals(p, "than the others" + p, last.getText());
			double mark = last.getWidth() - lineW;
			assertTrue(p, mark > 0.5);
			// centred with the mark: half of it further left than the bare line
			assertEquals(p, bareLast.getX() - mark / 2, last.getX(), 1e-6);
			double[] m = measure(ctr + run(label + p), box);
			assertEquals(p, 0, m[1], 0);
			assertEquals(p, bareM[0], m[0], 1e-6);
		}
		// not trailing: the mark counts, and the word goes down a line
		List<Drawing.Text> mid = texts("lIns=\"0\" rIns=\"0\"", "", "<a:p>" + ctr + run(label.replace("the others", "the. others")) + "</a:p>", box);
		assertEquals(bare.size() + 1, mid.size());
		assertEquals("others", mid.get(mid.size() - 1).getText());
	}

	/** The text measure of a body of one paragraph (its content given) in a box widthPt wide and 100pt tall: {block height, overflow, ...} */
	private static double[] measure(String para, int widthPt) throws Exception {
		String xml = "<dsp:txBody xmlns:dsp=\"" + DSP + "\" xmlns:a=\"" + A + "\"><a:bodyPr lIns=\"0\" rIns=\"0\"/><a:p>" + para + "</a:p></dsp:txBody>";
		org.docx4j.dml.CTTextBody body = (org.docx4j.dml.CTTextBody) XmlUtils.unwrap(XmlUtils.unmarshalString(xml, Context.jc, org.docx4j.dml.CTTextBody.class));
		return org.docx4j.chart.render.api.DiagramTextMeasures.of(FONTS, ThemeColors.of((org.docx4j.dml.Theme) null)).measure(body, widthPt, 100);
	}

	/** The nearest statement wins, for the bullet and the count alike: an own buAutoNum over the list style's buNone */
	@Test
	public void anOwnAutoNumberOverTheListStylesNoneIsCounted() throws Exception {
		String lst = "<a:lstStyle><a:lvl1pPr><a:buNone/></a:lvl1pPr></a:lstStyle>";
		String num = "<a:pPr marL=\"228600\" indent=\"-228600\"><a:buAutoNum type=\"arabicPeriod\"/></a:pPr>";
		List<Drawing.Text> ts = texts("", lst, "<a:p>" + num + run("One") + "</a:p><a:p>" + num + run("Two") + "</a:p><a:p>" + run("Plain") + "</a:p>", 200);
		List<String> s = new ArrayList<String>();
		for (Drawing.Text t : ts) s.add(t.getText());
		assertEquals(java.util.Arrays.asList("1.", "One", "2.", "Two", "Plain"), s);
	}

	@Test
	public void aLevelOutOfRangeIsTheNearest() throws Exception {
		List<Drawing.Text> ts = texts("", "", "<a:p><a:pPr lvl=\"-3\"><a:buAutoNum type=\"arabicPeriod\"/></a:pPr>" + run("Low") + "</a:p>"
				+ "<a:p><a:pPr lvl=\"20\"><a:buChar char=\"-\"/></a:pPr>" + run("High") + "</a:p>", 200);
		assertEquals(4, ts.size());
		assertEquals("1.", ts.get(0).getText());
		assertEquals("-", ts.get(2).getText());
	}

	@Test
	public void verticalTextIsTurnedAQuarter() throws Exception {
		assertEquals(90, texts("vert=\"vert\"", "", "<a:p>" + run("Down") + "</a:p>", 200).get(0).getAngle(), 1e-9);
		assertEquals(270, texts("vert=\"vert270\"", "", "<a:p>" + run("Up") + "</a:p>", 200).get(0).getAngle(), 1e-9);
	}

	private static CTDataModel data(String pts, String cxns) throws Exception {
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:dataModel xmlns:dgm=\"" + DGM + "\" xmlns:a=\"" + A + "\"><dgm:ptLst>" + pts
				+ "</dgm:ptLst><dgm:cxnLst>" + cxns + "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>"));
	}

	private static String pt(String id, String t) {
		return "<dgm:pt modelId=\"" + id + "\"><dgm:prSet/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang=\"en-US\"/><a:t>" + t
				+ "</a:t></a:r></a:p></dgm:t></dgm:pt>";
	}

	private static String parOf(String src, String dest, int ord) {
		return "<dgm:cxn modelId=\"c" + src + dest + "\" srcId=\"" + src + "\" destId=\"" + dest + "\" srcOrd=\"" + ord + "\" destOrd=\"0\"/>";
	}

	private static List<Drawing.Text> list(CTDataModel data, long cx, long cy, ShapeRenderer.Drawn[] drawn) {
		drawn[0] = ShapeRenderer.drawDiagramList(data, FONTS, ThemeColors.of((org.docx4j.dml.Theme) null), cx, cy);
		List<Drawing.Text> out = new ArrayList<Drawing.Text>();
		for (Object o : drawn[0].getDrawing().getItems()) if (o instanceof Drawing.Text) out.add((Drawing.Text) o);
		return out;
	}

	/** With no document point, the points no connection makes a child are the tops, their children a level down */
	@Test
	public void aListWithNoDocumentPointKeepsItsLevels() throws Exception {
		ShapeRenderer.Drawn[] d = new ShapeRenderer.Drawn[1];
		List<Drawing.Text> ts = list(data(pt("b", "Child") + pt("a", "Top"), parOf("a", "b", 0)), 2540000, 1270000, d);
		assertEquals(2, ts.size());
		assertEquals("Top", ts.get(0).getText());
		assertEquals("Child", ts.get(1).getText());
		assertEquals(18, ts.get(1).getX() - ts.get(0).getX(), 1e-6);
	}

	/** A list too long for its extent at 6pt is drawn at 6pt and cut off at the extent: its bounds are the extent */
	@Test
	public void aListTooLongForItsExtentIsCutOffThere() throws Exception {
		StringBuilder pts = new StringBuilder("<dgm:pt modelId=\"doc\" type=\"doc\"><dgm:prSet/><dgm:spPr/></dgm:pt>"), cx = new StringBuilder();
		for (int i = 0; i < 60; i++) {
			pts.append(pt("n" + i, "Item " + i));
			cx.append(parOf("doc", "n" + i, i));
		}
		ShapeRenderer.Drawn[] d = new ShapeRenderer.Drawn[1];
		List<Drawing.Text> ts = list(data(pts.toString(), cx.toString()), 2540000, 1270000, d);
		assertEquals(60, ts.size());
		assertEquals(6, ts.get(0).getFont().getSize2D(), 1e-6);
		assertTrue(ts.get(59).getBaseline() > 100);
		assertEquals(new java.awt.geom.Rectangle2D.Double(0, 0, 200, 100), d[0].getBounds());
	}
}
