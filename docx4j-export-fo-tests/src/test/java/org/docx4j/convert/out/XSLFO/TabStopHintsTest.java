package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.fo.CapabilitySwitches;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.DocumentSettingsPart;
import org.docx4j.wml.CTSettings;
import org.docx4j.wml.Document;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * A tab in the middle of a line becomes an fo:leader of no length marked
 * docx4j:tab, and its paragraph's block carries the tab stops the line manager
 * places it against (docx4j:tabs, docx4j:tab-default, docx4j:tab-ind).  Both FO
 * pathways.  What the line manager then does with them is
 * org.docx4j.fop.wordlayout.TabStopTest.  The tests are of a renderer without the fork's fixed-tab-beside-obstacle
 * (2.12-docx4j.2) unless they switch it on; its own tests are LeadingTabMarkTest's.
 *
 * @since 17.0.5
 */
public class TabStopHintsTest {

	@Before
	public void withoutTheNewCapabilities() {
		CapabilitySwitches.noneOfThem();
	}

	@After
	public void reset() {
		CapabilitySwitches.reset();
	}

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final String NS = "http://docx4j.org/fop/word-layout";

	private static final int[] FLAGS = { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static org.w3c.dom.Document fo(String body, String defaultTabStop, int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document)XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "</w:body></w:document>"));
		if (defaultTabStop!=null) {
			DocumentSettingsPart settings = new DocumentSettingsPart();
			settings.setJaxbElement((CTSettings)XmlUtils.unmarshalString(
					"<w:settings " + W + "><w:defaultTabStop w:val=\"" + defaultTabStop + "\"/>"
					+ "<w:decimalSymbol w:val=\",\"/></w:settings>", org.docx4j.jaxb.Context.jc, CTSettings.class));
			pkg.getMainDocumentPart().addTargetPart(settings);
		}
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new java.io.ByteArrayInputStream(baos.toByteArray()));
	}

	private static Element firstBlockWithTabs(org.w3c.dom.Document doc) {
		NodeList nl = doc.getElementsByTagNameNS(FO, "block");
		for (int i = 0; i < nl.getLength(); i++) {
			Element b = (Element) nl.item(i);
			if (b.hasAttributeNS(NS, "tabs")) return b;
		}
		return null;
	}

	private static Element firstTabLeader(org.w3c.dom.Document doc) {
		NodeList nl = doc.getElementsByTagNameNS(FO, "leader");
		for (int i = 0; i < nl.getLength(); i++) {
			Element l = (Element) nl.item(i);
			if (l.hasAttributeNS(NS, "tab")) return l;
		}
		return null;
	}

	@Test
	public void aTabAfterTextIsALeaderAndItsBlockCarriesTheStops() throws Exception {
		org.docx4j.convert.out.fo.WordLayoutOn.assume(); // CR-071 D7: Word layout is the renderer's
		String body = "<w:p><w:pPr><w:tabs>"
				+ "<w:tab w:val=\"left\" w:pos=\"1000\"/>"
				+ "<w:tab w:val=\"right\" w:leader=\"dot\" w:pos=\"4000\"/>"
				+ "<w:tab w:val=\"clear\" w:pos=\"5000\"/>"
				+ "</w:tabs><w:ind w:left=\"720\" w:hanging=\"360\"/></w:pPr>"
				+ "<w:r><w:t>a</w:t><w:tab/><w:t>b</w:t><w:tab/><w:t>c</w:t></w:r></w:p>";
		for (int flag : FLAGS) {
			org.w3c.dom.Document doc = fo(body, "567", flag);
			Element block = firstBlockWithTabs(doc);
			assertTrue("no tab stops on the block", block!=null);
			// a w:val="clear" removes the inherited stop at that position and is not
			// itself a stop (ECMA-376 17.3.1.37/.38): here there is nothing at 5000 to
			// remove, so it simply disappears.  Until 17.1.0 StyleUtil copied clears
			// through as ordinary stops.
			assertEquals("1000:left:none;4000:right:dot",
					block.getAttributeNS(NS, "tabs"));
			assertEquals("567", block.getAttributeNS(NS, "tab-default"));
			assertEquals("720:-360:,", block.getAttributeNS(NS, "tab-ind"));

			Element leader = firstTabLeader(doc);
			assertTrue("no tab leader", leader!=null);
			assertEquals("0pt", leader.getAttribute("leader-length"));
			// which stop a tab reaches is decided at layout time, so every tab of the
			// paragraph gets the paragraph's own leader and the line manager keeps it
			// only on the tabs whose resolved stop draws one (@since 17.1.0; until then
			// the n-th tab took the n-th stop's leader, which lost the dots of a TOC
			// entry whose tab count differs from its stop count)
			NodeList leaders = doc.getElementsByTagNameNS(FO, "leader");
			assertEquals(2, leaders.getLength());
			assertEquals("dots", ((Element) leaders.item(0)).getAttribute("leader-pattern"));
			assertEquals("dots", ((Element) leaders.item(1)).getAttribute("leader-pattern"));
			assertEquals("reference-area", leader.getAttribute("leader-alignment"));
		}
	}

	@Test
	public void aParagraphWithoutTabsCarriesNoStops() throws Exception {
		for (int flag : FLAGS) {
			org.w3c.dom.Document doc = fo("<w:p><w:r><w:t>plain</w:t></w:r></w:p>", null, flag);
			assertTrue(firstBlockWithTabs(doc)==null);
		}
	}

	@Test
	public void theDefaultTabStopIs720TwipsWhenTheDocumentDoesNotSayOtherwise() throws Exception {
		org.docx4j.convert.out.fo.WordLayoutOn.assume(); // CR-071 D7: Word layout is the renderer's
		for (int flag : FLAGS) {
			org.w3c.dom.Document doc = fo(
					"<w:p><w:r><w:t>a</w:t><w:tab/><w:t>b</w:t></w:r></w:p>", null, flag);
			Element block = firstBlockWithTabs(doc);
			assertTrue("no tab stops on the block", block!=null);
			assertEquals("", block.getAttributeNS(NS, "tabs"));
			assertEquals("720", block.getAttributeNS(NS, "tab-default"));
			assertEquals("0:0:.", block.getAttributeNS(NS, "tab-ind"));
		}
	}

	/** With the Word layout managers off there is nothing to place a tab during
	 *  layout, so a tab after text keeps the old stand-in of three no-break spaces. */
	@Test
	public void withoutTheLayoutManagersATabAfterTextIsStillThreeSpaces() throws Exception {
		org.docx4j.Docx4jProperties.setProperty("docx4j.convert.out.fo.wordLayout", Boolean.FALSE);
		try {
			for (int flag : FLAGS) {
				org.w3c.dom.Document doc = fo(
						"<w:p><w:r><w:t>a</w:t><w:tab/><w:t>b</w:t></w:r></w:p>", null, flag);
				assertTrue(firstTabLeader(doc)==null);
				assertTrue(firstBlockWithTabs(doc)==null);
				assertEquals(0, doc.getElementsByTagNameNS(FO, "leader").getLength());
				boolean spaces = false;
				NodeList nl = doc.getElementsByTagNameNS(FO, "inline");
				for (int i = 0; i < nl.getLength(); i++) {
					if ("   ".equals(nl.item(i).getTextContent())) spaces = true;
				}
				assertTrue("no three-space stand-in", spaces);
			}
		} finally {
			org.docx4j.Docx4jProperties.setProperty("docx4j.convert.out.fo.wordLayout", Boolean.TRUE);
		}
	}

	/**
	 * A tab which begins a paragraph and reaches a <em>left</em> stop is a fixed leader
	 * of the distance to that stop: nothing about it depends on layout.
	 *
	 * @since 17.1.0 (the assertion; the behaviour is 17.0.5's)
	 */
	@Test
	public void aLeadingTabToALeftStopIsAFixedLeader() throws Exception {
		String body = "<w:p><w:pPr><w:tabs><w:tab w:val=\"left\" w:pos=\"2880\"/></w:tabs></w:pPr>"
				+ "<w:r><w:tab/><w:t>Page 1 of 2</w:t></w:r></w:p>";
		for (int flag : FLAGS) {
			org.w3c.dom.Document doc = fo(body, null, flag);
			assertTrue("a left stop needs no layout", firstTabLeader(doc)==null);
			Element leader = (Element) doc.getElementsByTagNameNS(FO, "leader").item(0);
			assertEquals("144pt", leader.getAttribute("leader-length"));   // 2880 twips
			assertEquals("space", leader.getAttribute("leader-pattern"));
			// with the fork's fixed-tab-beside-obstacle (2.12-docx4j.2), the same fixed leader, marked so that the renderer
			// measures it from the margin beside an obstacle (and leaves it as written elsewhere; where Word layout is on)
			if (!CapabilitySwitches.marksWritten()) continue;
			CapabilitySwitches.fixedTabBesideObstacle(true);
			leader = (Element) fo(body, null, flag).getElementsByTagNameNS(FO, "leader").item(0);
			CapabilitySwitches.fixedTabBesideObstacle(false);
			assertEquals("144pt", leader.getAttribute("leader-length"));
			assertEquals("space", leader.getAttribute("leader-pattern"));
			assertEquals("fixed", leader.getAttributeNS(NS, "tab"));
		}
	}

	/**
	 * A tab which begins a paragraph and reaches a centre, right or decimal stop is not:
	 * the text after it has to be measured before the tab's width is known, so it takes
	 * the ordinary zero-length docx4j:tab leader and the line manager settles it.  A
	 * fixed leader of the stop's full offset laid a right stop out as a left one - the
	 * text <i>began</i> on the stop instead of <i>ending</i> there (a corpus footer's
	 * "Page 1 von 2" began at 539.8 where Word ends it at 540.3, 46pt past the margin).
	 *
	 * @since 17.1.0
	 */
	@Test
	public void aLeadingTabToARightOrCentreStopIsLaidOut() throws Exception {
		org.docx4j.convert.out.fo.WordLayoutOn.assume(); // CR-071 D7: Word layout is the renderer's
		for (String val : new String[] { "right", "center", "decimal" }) {
			String body = "<w:p><w:pPr><w:tabs><w:tab w:val=\"" + val + "\" w:pos=\"9356\"/></w:tabs></w:pPr>"
					+ "<w:r><w:tab/><w:t>Page 1 von 2</w:t></w:r></w:p>";
			for (int flag : FLAGS) {
				org.w3c.dom.Document doc = fo(body, null, flag);
				Element leader = firstTabLeader(doc);
				assertTrue(val + ": a leading tab to an aligned stop must be laid out", leader!=null);
				assertEquals("0pt", leader.getAttribute("leader-length"));
				Element block = firstBlockWithTabs(doc);
				assertTrue(val + ": the stops must travel to the line manager", block!=null);
				assertEquals("9356:" + val + ":none", block.getAttributeNS(NS, "tabs"));
			}
		}
	}

	/** ... and a second leading tab which lands on the default grid past a right stop
	 *  is a left stop again, so it keeps its fixed leader. */
	@Test
	public void aLeadingTabPastTheLastCustomStopIsAFixedLeaderAgain() throws Exception {
		org.docx4j.convert.out.fo.WordLayoutOn.assume(); // CR-071 D7: Word layout is the renderer's
		String body = "<w:p><w:pPr><w:tabs><w:tab w:val=\"right\" w:pos=\"1000\"/></w:tabs></w:pPr>"
				+ "<w:r><w:tab/><w:tab/><w:t>x</w:t></w:r></w:p>";
		for (int flag : FLAGS) {
			org.w3c.dom.Document doc = fo(body, "720", flag);
			NodeList leaders = doc.getElementsByTagNameNS(FO, "leader");
			assertEquals(2, leaders.getLength());
			// the first reaches the right stop at 1000 twips: laid out
			assertEquals("0pt", ((Element) leaders.item(0)).getAttribute("leader-length"));
			assertTrue(((Element) leaders.item(0)).hasAttributeNS(NS, "tab"));
			// the second reaches the default grid at 1440 twips, which is a left stop
			assertEquals("22pt", ((Element) leaders.item(1)).getAttribute("leader-length"));
		}
	}

	/** A table of contents keeps the stretching dot leader it has always had: its
	 *  stop is the right margin and FOP's text-align-last="justify" puts the page
	 *  number there, absorbing what an unresolved page-number citation loses. */
	@Test
	public void aTableOfContentsKeepsItsStretchingLeader() throws Exception {
		String body = "<w:p><w:pPr><w:tabs><w:tab w:val=\"right\" w:leader=\"dot\" w:pos=\"9016\"/></w:tabs></w:pPr>"
				+ "<w:r><w:t>Chapter one</w:t><w:tab/><w:t>7</w:t></w:r></w:p>";
		for (int flag : FLAGS) {
			org.w3c.dom.Document doc = fo(body, null, flag);
			assertTrue("a TOC tab must not become a laid-out tab", firstTabLeader(doc)==null);
			assertTrue("no stops belong on a TOC block", firstBlockWithTabs(doc)==null);
			Element leader = (Element) doc.getElementsByTagNameNS(FO, "leader").item(0);
			assertEquals("dots", leader.getAttribute("leader-pattern"));
			assertEquals("100%", leader.getAttribute("leader-length.maximum"));
		}
	}
}
