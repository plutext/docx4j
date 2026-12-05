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

package org.docx4j.diff;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.transform.stream.StreamResult;

import org.docx4j.XmlUtils;
import org.docx4j.model.revisions.TrackedChanges;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Body;
import org.docx4j.wml.Document;
import org.junit.After;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

/**
 * Moves, as Word's Compare writes them with its Moves setting on (CR-096 phase 6; sections 3.14 and 3.15): each
 * case is one Word's redlines of purpose-built pairs showed (the case's name there is given), rebuilt small.
 * Every redline round-trips: accepting all its changes gives the newer document and rejecting them the older,
 * paragraph by paragraph, with each paragraph's alignment and its bold text.
 * <p>
 * A redline is read as its paragraphs: each its mark (MOVEFROM, MOVETO, INS, DEL or kept) and its text, with
 * [&lt;moved from&lt;], [&gt;moved to&gt;], [-deleted-] and [+inserted+], and the range markers {FS n} {FE n} {TS n}
 * {TE n}, n numbering the moves' names in the order met; a marker among the blocks is a line of its own.
 */
public class MovesAsWordComparesTest {

	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
	private static final String NS = "xmlns:w=\"" + W + "\"";
	private static final String SECT = "<w:sectPr><w:pgSz w:w=\"12240\" w:h=\"15840\"/></w:sectPr>";

	static final String A = "Alban berol cadiz dorne elmar fosca girta holme ivrea jurat.";
	static final String B = "Kelso lumen mirza norba oswin pradu quila rhone salva tigre.";
	static final String C = "Ulmer varna welby xenia yarde zoran abner bixby corin delph.";
	static final String D = "Egbert farol gamma hindo istra jowel kappa lenox mirth nonce.";
	static final String F1 = "Filler one stands here unchanged in both of the documents compared.";
	static final String F2 = "Filler two stands here unchanged as well and says another thing.";
	static final String F3 = "Filler three is the last of them and differs from the two before.";

	@After
	public void switchesBack() {
		MoveMarkup.wholeToStart = true;
	}

	static String r(String text) {
		return "<w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	static String p(String text) {
		return "<w:p>" + (text.isEmpty() ? "" : r(text)) + "</w:p>";
	}

	static String anchor(int i) {
		return p("Anchor " + i + ": this paragraph is the same in both documents, and unlike any other.");
	}

	static String tbl(String... cells) {
		StringBuilder s = new StringBuilder("<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid>");
		for (int i = 0; i < cells.length; i++) s.append("<w:gridCol w:w=\"3000\"/>");
		s.append("</w:tblGrid><w:tr>");
		for (String cell : cells) s.append("<w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr>").append(cell).append("</w:tc>");
		return s.append("</w:tr></w:tbl>").toString();
	}

	static Body body(String... blocks) throws Exception {
		StringBuilder b = new StringBuilder();
		for (String block : blocks) b.append(block);
		return ((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>" + b + SECT + "</w:body></w:document>")).getBody();
	}

	static String redline(Body newer, Body older, Boolean moves) {
		return redline(newer, older, moves, null);
	}

	/** @param target which Word's redline (CR-096 phase 7); null for the default */
	static String redline(Body newer, Body older, Boolean moves, CompareTarget target) {
		StringWriter sw = new StringWriter();
		Differencer d = new Differencer();
		if (moves != null) d.setCompareMoves(moves);
		if (target != null) d.setCompareTarget(target);
		d.diff(newer, older, new StreamResult(sw), "test", GoldenOutputTest.fixedDate(), null, null);
		String out = sw.toString();
		assertFalse("diffx markup in the redline: " + out, Pattern.compile("\\sdfx:[A-Za-z]+=|<(dfx:)?(ins|del)[ >]|\\s(ins|del):[A-Za-z]+=").matcher(out).find());
		return out;
	}

	private static Element parse(String redline) throws Exception {
		javax.xml.parsers.DocumentBuilderFactory f = javax.xml.parsers.DocumentBuilderFactory.newInstance();
		f.setNamespaceAware(true);
		return f.newDocumentBuilder().parse(new InputSource(new StringReader(redline))).getDocumentElement();
	}

	private static boolean isW(Node n, String local) {
		return n.getNodeType() == Node.ELEMENT_NODE && W.equals(n.getNamespaceURI()) && local.equals(n.getLocalName());
	}

	private static Element child(Node e, String local) {
		for (Node c = e.getFirstChild(); c != null; c = c.getNextSibling()) if (isW(c, local)) return (Element) c;
		return null;
	}

	/** The redline as lines (see the class) */
	static List<String> view(String redline) throws Exception {
		List<String> out = new ArrayList<String>();
		blocks(parse(redline), "", out, new HashMap<String, Integer>(), new HashMap<String, Integer>());
		return out;
	}

	private static String marker(Node c, Map<String, Integer> names, Map<String, Integer> ids) {
		if (c.getNodeType() != Node.ELEMENT_NODE || !W.equals(c.getNamespaceURI())) return null;
		String local = c.getLocalName(), id = ((Element) c).getAttributeNS(W, "id");
		if (local.endsWith("RangeStart") && local.startsWith("move")) {
			String name = ((Element) c).getAttributeNS(W, "name");
			if (!names.containsKey(name)) names.put(name, names.size() + 1);
			ids.put(local.substring(0, 6) + id, names.get(name));
			return "{" + (local.startsWith("moveFrom") ? "FS " : "TS ") + names.get(name) + "}";
		}
		if (local.endsWith("RangeEnd") && local.startsWith("move")) {
			return "{" + (local.startsWith("moveFrom") ? "FE " : "TE ") + ids.get(local.substring(0, 6) + id) + "}";
		}
		return null;
	}

	private static void blocks(Node parent, String prefix, List<String> out, Map<String, Integer> names, Map<String, Integer> ids) {
		for (Node c = parent.getFirstChild(); c != null; c = c.getNextSibling()) {
			String m = marker(c, names, ids);
			if (m != null) out.add(prefix + m);
			else if (isW(c, "p")) out.add(prefix + paragraph((Element) c, names, ids));
			else if (isW(c, "tbl")) {
				int cell = 0;
				for (Node tr = c.getFirstChild(); tr != null; tr = tr.getNextSibling()) {
					if (!isW(tr, "tr")) continue;
					for (Node tc = tr.getFirstChild(); tc != null; tc = tc.getNextSibling()) {
						if (isW(tc, "tc")) blocks(tc, prefix + "c" + (++cell) + " | ", out, names, ids);
					}
				}
			} else if (isW(c, "sdt")) blocks(child(c, "sdtContent"), prefix, out, names, ids);
		}
	}

	private static String paragraph(Element p, Map<String, Integer> names, Map<String, Integer> ids) {
		String state = "kept";
		StringBuilder s = new StringBuilder();
		Element pPr = child(p, "pPr"), rPr = pPr == null ? null : child(pPr, "rPr");
		if (rPr != null) {
			for (String[] mark : new String[][] { { "ins", "INS" }, { "del", "DEL" }, { "moveFrom", "MOVEFROM" }, { "moveTo", "MOVETO" } }) {
				if (child(rPr, mark[0]) != null) state = mark[1];
			}
		}
		if (pPr != null && child(pPr, "pPrChange") != null) s.append("{pPrChange}");
		String open = null;
		StringBuilder run = new StringBuilder();
		for (Node c = p.getFirstChild(); c != null; c = c.getNextSibling()) {
			String m = marker(c, names, ids);
			String kind = isW(c, "ins") ? "+" : isW(c, "del") ? "-" : isW(c, "moveFrom") ? "<" : isW(c, "moveTo") ? ">" : isW(c, "r") ? "" : null;
			if (m == null && kind == null) continue;
			if (m != null || !kind.equals(open)) {
				if (open != null && run.length() > 0) s.append(open.isEmpty() ? run : "[" + open + run + open + "]");
				run.setLength(0);
				open = m != null ? null : kind;
			}
			if (m != null) {
				s.append(m);
				continue;
			}
			for (Node r = kind.isEmpty() ? c : c.getFirstChild(); r != null; r = kind.isEmpty() ? null : r.getNextSibling()) {
				String inside = kind.isEmpty() ? null : marker(r, names, ids);
				if (inside != null) {
					// a range's marker inside a wrapper (two ranges sharing one): the text so far, the marker, and on
					if (run.length() > 0) s.append("[" + open + run + open + "]");
					run.setLength(0);
					s.append(inside);
					continue;
				}
				if (!isW(r, "r")) continue;
				Element props = child(r, "rPr");
				if (props != null && child(props, "rPrChange") != null) run.append("{fmt}");
				for (Node t = r.getFirstChild(); t != null; t = t.getNextSibling()) {
					if (isW(t, "t") || isW(t, "delText")) run.append(t.getTextContent());
				}
			}
		}
		if (open != null && run.length() > 0) s.append(open.isEmpty() ? run : "[" + open + run + open + "]");
		return state + " " + s;
	}

	/** Each paragraph of a body: its table depth, its alignment, its text, and its bold text */
	private static List<String> describe(Node parent, int depth, List<String> out) {
		for (Node c = parent.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (isW(c, "p")) {
				StringBuilder text = new StringBuilder(), bold = new StringBuilder();
				String left = "";
				for (Node r = c.getFirstChild(); r != null; r = r.getNextSibling()) {
					if (r.getNodeType() == Node.ELEMENT_NODE && !isW(r, "r") && !isW(r, "pPr")) left += " LEFT:" + r.getLocalName();
					if (!isW(r, "r")) continue;
					Element props = child(r, "rPr");
					if (props != null && child(props, "rPrChange") != null) left += " LEFT:rPrChange";
					for (Node t = r.getFirstChild(); t != null; t = t.getNextSibling()) {
						if (!isW(t, "t")) continue;
						text.append(t.getTextContent());
						if (props != null && child(props, "b") != null) bold.append(t.getTextContent());
					}
				}
				Element pPr = child(c, "pPr"), jc = pPr == null ? null : child(pPr, "jc"), rPr = pPr == null ? null : child(pPr, "rPr");
				if (pPr != null && child(pPr, "pPrChange") != null) left += " LEFT:pPrChange";
				if (rPr != null && (child(rPr, "ins") != null || child(rPr, "del") != null || child(rPr, "moveFrom") != null || child(rPr, "moveTo") != null)) left += " LEFT:mark";
				out.add(depth + ":" + (jc == null ? "-" : jc.getAttributeNS(W, "val")) + ":" + text + (bold.length() > 0 ? " BOLD:" + bold : "") + left);
			} else if (isW(c, "tbl") || isW(c, "tr")) {
				describe(c, depth, out);
			} else if (isW(c, "tc")) {
				describe(c, depth + 1, out);
				out.add((depth + 1) + ":</tc>");
			} else if (isW(c, "sdt")) {
				describe(child(c, "sdtContent"), depth, out);
			} else if (c.getNodeType() == Node.ELEMENT_NODE && c.getLocalName().startsWith("move")) {
				out.add("LEFT:" + c.getLocalName());
			}
		}
		return out;
	}

	static List<String> describe(Body body) throws Exception {
		Document document = org.docx4j.jaxb.Context.getWmlObjectFactory().createDocument();
		document.setBody(body);
		return describe(child(parse(XmlUtils.marshaltoString(document, true, false)), "body"), 0, new ArrayList<String>());
	}

	static WordprocessingMLPackage asPackage(String redline) throws Exception {
		String xml = redline.substring(redline.indexOf("<w:body"));
		xml = xml.replaceFirst("<w:body[^>]*>", "<w:body>");
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + ">" + xml + "</w:document>"));
		return pkg;
	}

	/** The redline, having checked that it is well made and that accepting gives the newer and rejecting the older, exactly */
	private static List<String> compared(Body newer, Body older) throws Exception {
		return compared(newer, older, null);
	}

	private static List<String> compared(Body newer, Body older, Boolean moves) throws Exception {
		return compared(newer, older, moves, null);
	}

	static List<String> compared(Body newer, Body older, Boolean moves, CompareTarget target) throws Exception {
		String redline = redline(newer, older, moves, target);
		wellMade(redline);
		WordprocessingMLPackage accepted = asPackage(redline);
		TrackedChanges.acceptAll(accepted);
		assertEquals("accept all\n" + redline, describe(newer), describe(accepted.getMainDocumentPart().getJaxbElement().getBody()));
		WordprocessingMLPackage rejected = asPackage(redline);
		TrackedChanges.rejectAll(rejected);
		assertEquals("reject all\n" + redline, describe(older), describe(rejected.getMainDocumentPart().getJaxbElement().getBody()));
		return view(redline);
	}

	/** Every w:id once; each move's name on one range each way; each range's end after its start; no moved text outside a range */
	static void wellMade(String redline) {
		Set<String> ids = new HashSet<String>();
		Matcher m = Pattern.compile("<w:(ins|del|moveFrom|moveTo|moveFromRangeStart|moveToRangeStart|rPrChange|pPrChange|cellIns|cellDel)\\b[^>]*?w:id=\"(\\d+)\"").matcher(redline);
		while (m.find()) assertTrue("the w:id " + m.group(2) + " twice in\n" + redline, ids.add(m.group(2)));
		Map<String, int[]> names = new HashMap<String, int[]>();
		Map<String, Integer> startAt = new HashMap<String, Integer>();
		m = Pattern.compile("<w:move(From|To)RangeStart\\b[^>]*>").matcher(redline);
		while (m.find()) {
			String tag = m.group();
			Matcher name = Pattern.compile("w:name=\"(move\\d+)\"").matcher(tag), id = Pattern.compile("w:id=\"(\\d+)\"").matcher(tag);
			assertTrue(tag, name.find() && id.find());
			assertTrue(tag, tag.contains("w:author=\"test\"") && tag.contains("w:date="));
			if (!names.containsKey(name.group(1))) names.put(name.group(1), new int[2]);
			names.get(name.group(1))["From".equals(m.group(1)) ? 0 : 1]++;
			startAt.put(m.group(1) + id.group(1), m.start());
		}
		for (Map.Entry<String, int[]> e : names.entrySet()) {
			assertTrue(e.getKey() + " has not one range each way\n" + redline, e.getValue()[0] == 1 && e.getValue()[1] == 1);
		}
		m = Pattern.compile("<w:move(From|To)RangeEnd\\b[^>]*w:id=\"(\\d+)\"").matcher(redline);
		int ends = 0;
		while (m.find()) {
			Integer start = startAt.get(m.group(1) + m.group(2));
			assertTrue("a range end with no start before it\n" + redline, start != null && start < m.start());
			ends++;
		}
		assertEquals("each range has its end\n" + redline, startAt.size(), ends);
	}

	static void assertLines(List<String> view, String... expected) {
		assertEquals(String.join("\n", expected), String.join("\n", view));
	}

	// ------------------------------------------------------------------ whole paragraphs

	/** D1, and round 1: a paragraph moved past three others.  Its marks move; the range starts in it and ends after it */
	@Test public void aParagraphMovedIsAMoveMarksAndAll() throws Exception {
		List<String> view = compared(body(anchor(1), p(F1), p(F2), p(F3), p(A), anchor(2)), body(anchor(1), p(A), p(F1), p(F2), p(F3), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "MOVEFROM {FS 1}[<" + A + "<]", "{FE 1}", "kept " + F1, "kept " + F2, "kept " + F3,
				"MOVETO {TS 1}[>" + A + ">]", "{TE 1}", "kept " + text(anchor(2)));
	}

	static String text(String paragraph) {
		return paragraph.replaceAll("<[^>]+>", "");
	}

	/** D4: two paragraphs of the same length swapped: the older's first stays, the second moves up */
	@Test public void ofTwoSwappedTheOldersFirstStays() throws Exception {
		List<String> view = compared(body(anchor(1), p(B), p(A), anchor(2)), body(anchor(1), p(A), p(B), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "MOVETO {TS 1}[>" + B + ">]", "{TE 1}", "kept " + A, "MOVEFROM {FS 1}[<" + B + "<]", "{FE 1}",
				"kept " + text(anchor(2)));
	}

	/** D5: a short paragraph and a long one swapped: the short one moves, whichever came first */
	@Test public void theSideHoldingMoreTextStays() throws Exception {
		String shorter = "Mokapa pimogi.";
		List<String> view = compared(body(anchor(1), p(A + " " + B), p(shorter), anchor(2)), body(anchor(1), p(shorter), p(A + " " + B), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "MOVEFROM {FS 1}[<" + shorter + "<]", "{FE 1}", "kept " + A + " " + B, "MOVETO {TS 1}[>" + shorter + ">]", "{TE 1}",
				"kept " + text(anchor(2)));
	}

	/** M3 and ME: three longer paragraphs moved past three shorter: the shorter move, as one range; and still with one of the longer edited */
	@Test public void aGroupMovesAsOneRangeAndAnEditedParagraphAmongThoseKeptCounts() throws Exception {
		String s1 = "Shorter one here.", s2 = "Shorter two here.", s3 = "Shorter three here.";
		List<String> view = compared(body(anchor(1), p(s1), p(s2), p(s3), p(A), p(B), p(C), anchor(2)), body(anchor(1), p(A), p(B), p(C), p(s1), p(s2), p(s3), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "MOVETO {TS 1}[>" + s1 + ">]", "MOVETO [>" + s2 + ">]", "MOVETO [>" + s3 + ">]", "{TE 1}",
				"kept " + A, "kept " + B, "kept " + C, "MOVEFROM {FS 1}[<" + s1 + "<]", "MOVEFROM [<" + s2 + "<]", "MOVEFROM [<" + s3 + "<]", "{FE 1}", "kept " + text(anchor(2)));
		// ME: the middle of the longer three with a word replaced; by the two unchanged alone the shorter would stay
		String l1 = "Longer first here now.", l3 = "Longer third here now.";
		view = compared(body(anchor(1), p(s1), p(s2), p(s3), p(l1), p(B.replace("norba", "nimbo")), p(l3), anchor(2)),
				body(anchor(1), p(l1), p(B), p(l3), p(s1), p(s2), p(s3), anchor(2)));
		assertEquals("kept " + B.replace("norba", "[-norba-][+nimbo+]"), view.get(6));
		assertEquals("MOVETO {TS 1}[>" + s1 + ">]", view.get(1));
	}

	/** MD, MN, MZ: a paragraph deleted between two moved, or inserted between them, makes two ranges; an empty one between them is in the range */
	@Test public void aRangeIsParagraphsTogetherOnBothSides() throws Exception {
		String fillers = p(F1) + p(F2) + p(F3);
		List<String> view = compared(body(anchor(1), fillers, p(A), p(C), anchor(2)), body(anchor(1), p(A), p(B), p(C), fillers, anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "MOVEFROM {FS 1}[<" + A + "<]", "{FE 1}", "DEL [-" + B + "-]", "MOVEFROM {FS 2}[<" + C + "<]", "{FE 2}",
				"kept " + F1, "kept " + F2, "kept " + F3, "MOVETO {TS 1}[>" + A + ">]", "MOVETO {TS 2}{TE 1}[>" + C + ">]", "{TE 2}", "kept " + text(anchor(2)));
		view = compared(body(anchor(1), fillers, p(A), p(B), p(C), anchor(2)), body(anchor(1), p(A), p(C), fillers, anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "MOVEFROM {FS 1}[<" + A + "<]", "MOVEFROM {FS 2}{FE 1}[<" + C + "<]", "{FE 2}",
				"kept " + F1, "kept " + F2, "kept " + F3, "MOVETO {TS 1}[>" + A + ">]", "{TE 1}", "INS [+" + B + "+]", "MOVETO {TS 2}[>" + C + ">]", "{TE 2}", "kept " + text(anchor(2)));
		view = compared(body(anchor(1), fillers, p(A), p(""), p(C), anchor(2)), body(anchor(1), p(A), p(""), p(C), fillers, anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "MOVEFROM {FS 1}[<" + A + "<]", "MOVEFROM ", "MOVEFROM [<" + C + "<]", "{FE 1}",
				"kept " + F1, "kept " + F2, "kept " + F3, "MOVETO {TS 1}[>" + A + ">]", "MOVETO ", "MOVETO [>" + C + ">]", "{TE 1}", "kept " + text(anchor(2)));
	}

	/** C1: a paragraph sharing words with the moved one, left at its old place, is inserted whole; the original is moved, not paired with it */
	@Test public void aMoveOutranksAPairing() throws Exception {
		String alike = A.replace("alban", "zzzzz").replace("cadiz", "yyyyy").replace("elmar", "xxxxx").replace("girta", "wwwww").replace("ivrea", "vvvvv").replace("Alban", "Qqqqq");
		List<String> view = compared(body(anchor(1), p(alike), p(F1), p(F2), p(A), anchor(2)), body(anchor(1), p(A), p(F1), p(F2), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "INS [+" + alike + "+]", "MOVEFROM {FS 1}[<" + A + "<]", "{FE 1}", "kept " + F1, "kept " + F2,
				"MOVETO {TS 1}[>" + A + ">]", "{TE 1}", "kept " + text(anchor(2)));
	}

	/** C3, C4: a copy added is inserted, and one of two the same removed is deleted: neither is a move.  And two characters are too few (round w11) */
	@Test public void aCopyIsNoMoveNorIsTextOfTwoCharacters() throws Exception {
		List<String> view = compared(body(anchor(1), p(A), p(F1), p(A), anchor(2)), body(anchor(1), p(A), p(F1), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "kept " + A, "kept " + F1, "INS [+" + A + "+]", "kept " + text(anchor(2)));
		view = compared(body(anchor(1), p(F1), p(A), anchor(2)), body(anchor(1), p(A), p(F1), p(A), anchor(2)));
		assertFalse(view.toString(), view.toString().contains("{FS"));
		view = compared(body(anchor(1), p("Ab"), p(F1), anchor(2)), body(anchor(1), p(F1), p("Ab"), anchor(2)));
		assertFalse(view.toString(), view.toString().contains("{FS"));
	}

	/** X1 and endfirst15: at the body's end a mark doesn't move: the text is moved, in a range inside its paragraph, and the marks are as without moves */
	@Test public void atTheBodysEndTheMarkStays() throws Exception {
		List<String> view = compared(body(anchor(1), p(F1), p(F2), p(A)), body(anchor(1), p(A), p(F1), p(F2)));
		assertLines(view, "kept " + text(anchor(1)), "DEL {FS 1}[<" + A + "<]{FE 1}", "kept " + F1, "INS " + F2, "kept {TS 1}[>" + A + ">]{TE 1}");
		view = compared(body(anchor(1), p(A), p(F1), p(F2)), body(anchor(1), p(F1), p(F2), p(A)));
		assertLines(view, "kept " + text(anchor(1)), "INS {TS 1}[>" + A + ">]{TE 1}", "kept " + F1, "DEL " + F2, "kept {FS 1}[<" + A + "<]{FE 1}");
	}

	/** EB, EC: a moved paragraph with a word made bold, and centred: both sides carry the newer's formatting and record the older's */
	@Test public void aMovedParagraphsFormattingChangeIsRecordedOnBothSides() throws Exception {
		String bold = "<w:p><w:pPr><w:jc w:val=\"center\"/></w:pPr>" + r("Alban berol ") + "<w:r><w:rPr><w:b/></w:rPr><w:t>cadiz</w:t></w:r>" + r(A.substring(17)) + "</w:p>";
		String redline = redline(body(anchor(1), p(F1), p(F2), bold, anchor(2)), body(anchor(1), p(A), p(F1), p(F2), anchor(2)), null);
		List<String> view = compared(body(anchor(1), p(F1), p(F2), bold, anchor(2)), body(anchor(1), p(A), p(F1), p(F2), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "MOVEFROM {pPrChange}{FS 1}[<Alban berol {fmt}cadiz" + A.substring(17) + "<]", "{FE 1}", "kept " + F1, "kept " + F2,
				"MOVETO {pPrChange}{TS 1}[>Alban berol {fmt}cadiz" + A.substring(17) + ">]", "{TE 1}", "kept " + text(anchor(2)));
		// both sides are centred and bold (the newer's), each recording none (the older's)
		assertEquals(redline, 2, redline.split("<w:jc [^>]*w:val=\"center\"/>", -1).length - 1);
		assertEquals(redline, 2, redline.split("<w:rPrChange ", -1).length - 1);
		assertEquals(redline, 2, redline.split("<w:pPrChange ", -1).length - 1);
		// each side's three runs in one wrapper (and its mark: two elements a side)
		assertEquals(redline, 2, redline.split("<w:moveFrom ", -1).length - 1);
		assertEquals(redline, 2, redline.split("<w:moveTo ", -1).length - 1);
	}

	/** T1, T2, C7: within a cell a paragraph moves (the cell's last mark staying); between two cells, and between the body and a cell, it is deleted and inserted */
	@Test public void aParagraphMovesWithinItsContainerOnly() throws Exception {
		List<String> view = compared(body(anchor(1), tbl(p(F1) + p(F2) + p(A), p("Label.")), anchor(2)), body(anchor(1), tbl(p(A) + p(F1) + p(F2), p("Label.")), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "c1 | DEL {FS 1}[<" + A + "<]{FE 1}", "c1 | kept " + F1, "c1 | INS " + F2, "c1 | kept {TS 1}[>" + A + ">]{TE 1}",
				"c2 | kept Label.", "kept " + text(anchor(2)));
		view = compared(body(anchor(1), tbl(p(F1), p(F2) + p(A)), anchor(2)), body(anchor(1), tbl(p(F1) + p(A), p(F2)), anchor(2)));
		assertFalse(view.toString(), view.toString().contains("{FS"));
		view = compared(body(anchor(1), tbl(p(F1) + p(A), p(F2)), anchor(2)), body(anchor(1), p(A), tbl(p(F1), p(F2)), anchor(2)));
		assertFalse(view.toString(), view.toString().contains("{FS"));
	}

	// ------------------------------------------------------------------ inside paragraphs

	/** U2, S4: two sentences of a paragraph swapped: one is moved, the spaces beside it deleted and inserted */
	@Test public void aSentenceMovesWithinItsParagraph() throws Exception {
		List<String> view = compared(body(anchor(1), p(B + " " + A), anchor(2)), body(anchor(1), p(A + " " + B), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "kept {TS 1}[>" + B + ">]{TE 1}[+ +]" + A + "[- -]{FS 1}[<" + B + "<]{FE 1}", "kept " + text(anchor(2)));
	}

	/** O1324: the middle two of four swapped: the white space marked is the one after the moved-to, and the one before the moved-from (T2) */
	@Test public void theSpaceBesideAMoveInsideAParagraph() throws Exception {
		List<String> view = compared(body(anchor(1), p(A + " " + C + " " + B + " " + D), anchor(2)), body(anchor(1), p(A + " " + B + " " + C + " " + D), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "kept " + A + " {TS 1}[>" + C + ">]{TE 1}[+ +]" + B + "[- -]{FS 1}[<" + C + "<]{FE 1} " + D, "kept " + text(anchor(2)));
	}

	/** UT: two sentences moved together are a range each, the space between them in the first; the two ranges of a side in one wrapper */
	@Test public void sentencesMovedTogetherAreARangeEach() throws Exception {
		String rest = C + " " + D + " " + F1;
		String redline = redline(body(anchor(1), p(rest + " " + A + " " + B), anchor(2)), body(anchor(1), p(A + " " + B + " " + rest), anchor(2)), null);
		List<String> view = compared(body(anchor(1), p(rest + " " + A + " " + B), anchor(2)), body(anchor(1), p(A + " " + B + " " + rest), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "kept {FS 1}[<" + A + " <]{FS 2}{FE 1}[<" + B + "<]{FE 2}[- -]" + rest + "[+ +]{TS 1}[>" + A + " >]{TS 2}{TE 1}[>" + B + ">]{TE 2}",
				"kept " + text(anchor(2)));
		// the two ranges of a side share one wrapper, as Word writes them
		assertEquals(redline, 1, redline.split("<w:moveFrom ", -1).length - 1);
		assertEquals(redline, 1, redline.split("<w:moveTo ", -1).length - 1);
	}

	/** SK, U8: a phrase carried within its sentence is no move, whatever its length */
	@Test public void aPhraseIsNoMove() throws Exception {
		String phrase = "mudope zenori dagepi rubogo napave ";
		String older = "Alban berol " + phrase + "cadiz dorne elmar fosca girta holme ivrea jurat kelso lumen mirza norba.";
		String newer = "Alban berol cadiz dorne elmar fosca girta holme ivrea jurat kelso " + phrase + "lumen mirza norba.";
		List<String> view = compared(body(anchor(1), p(newer), anchor(2)), body(anchor(1), p(older), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "kept Alban berol [-" + phrase + "-]cadiz dorne elmar fosca girta holme ivrea jurat kelso [+" + phrase + "+]lumen mirza norba.",
				"kept " + text(anchor(2)));
	}

	/** R9, R2, K6: a sentence from a paragraph's end to another's start; from the middle to a middle, and a label from start to start, their space with them */
	@Test public void aSentenceMovesBetweenParagraphs() throws Exception {
		List<String> view = compared(body(anchor(1), p(A), p(F1), p(F2), p(B + " " + C), anchor(2)), body(anchor(1), p(A + " " + B), p(F1), p(F2), p(C), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "kept " + A + "[- -]{FS 1}[<" + B + "<]{FE 1}", "kept " + F1, "kept " + F2, "kept {TS 1}[>" + B + ">]{TE 1}[+ +]" + C,
				"kept " + text(anchor(2)));
		view = compared(body(anchor(1), p(A + " " + C), p(F1 + " " + B + " " + F2), anchor(2)), body(anchor(1), p(A + " " + B + " " + C), p(F1 + " " + F2), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "kept " + A + " {FS 1}[<" + B + " <]{FE 1}" + C, "kept " + F1 + " {TS 1}[>" + B + " >]{TE 1}" + F2, "kept " + text(anchor(2)));
		view = compared(body(anchor(1), p(A), p(F1), p("Masuli dozobe. " + B), anchor(2)), body(anchor(1), p("Masuli dozobe. " + A), p(F1), p(B), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "kept {FS 1}[<Masuli dozobe. <]{FE 1}" + A, "kept " + F1, "kept {TS 1}[>Masuli dozobe. >]{TE 1}" + B, "kept " + text(anchor(2)));
	}

	/** S2, K0: a sentence from the end of one paragraph to the end of another, each keeping its other text, is no move (I4) */
	@Test public void fromAnEndToAnEndIsNoMove() throws Exception {
		List<String> view = compared(body(anchor(1), p(A), p(F1), p(F2), p(C + " " + B), anchor(2)), body(anchor(1), p(A + " " + B), p(F1), p(F2), p(C), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "kept " + A + "[- " + B + "-]", "kept " + F1, "kept " + F2, "kept " + C + "[+ " + B + "+]", "kept " + text(anchor(2)));
	}

	/** W1, W3, W5, w8's H2: text taken out to a new paragraph (a sentence, or a phrase), a paragraph joined to another's end, and one sentence of a deletion of two */
	@Test public void textMovesToAndFromAWholeParagraph() throws Exception {
		List<String> view = compared(body(anchor(1), p(A + " " + C), p(F1), p(B), anchor(2)), body(anchor(1), p(A + " " + B + " " + C), p(F1), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "kept " + A + " {FS 1}[<" + B + "<]{FE 1}[- -]" + C, "kept " + F1, "INS {TS 1}[>" + B + ">]{TE 1}", "kept " + text(anchor(2)));
		String sentence = "Alban berol cadiz dorne elmar vuzomu nibupi rofenu fosca girta holme ivrea jurat.";
		view = compared(body(anchor(1), p(sentence.replace("vuzomu nibupi rofenu ", "")), p(F1), p("vuzomu nibupi rofenu"), anchor(2)), body(anchor(1), p(sentence), p(F1), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "kept Alban berol cadiz dorne elmar {FS 1}[<vuzomu nibupi rofenu<]{FE 1}[- -]fosca girta holme ivrea jurat.", "kept " + F1,
				"INS {TS 1}[>vuzomu nibupi rofenu>]{TE 1}", "kept " + text(anchor(2)));
		view = compared(body(anchor(1), p(F1), p(B + " " + A), anchor(2)), body(anchor(1), p(A), p(F1), p(B), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "DEL {FS 1}[<" + A + "<]{FE 1}", "kept " + F1, "kept " + B + "[+ +]{TS 1}[>" + A + ">]{TE 1}", "kept " + text(anchor(2)));
		// w8's H2: three sentences into two paragraphs, the third deleted: the second is moved out of a deletion of two
		view = compared(body(anchor(1), p(A), p(B), anchor(2)), body(anchor(1), p(A + " " + B + " " + C), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "kept " + A + "[- -]{FS 1}[<" + B + "<]{FE 1}[- " + C + "-]", "INS {TS 1}[>" + B + ">]{TE 1}", "kept " + text(anchor(2)));
	}

	/**
	 * W9, and round w18's pre18: a paragraph joined to another's start is a move only where it outweighs the text it
	 * joins (P25: 25 words onto 10); ten words onto ten are deleted and inserted (P10).  The switch off moves both.
	 */
	@Test public void aParagraphJoinedToAnothersStart() throws Exception {
		Body newer = body(anchor(1), p(F1), p(F2), p(A + " " + B), anchor(2)), older = body(anchor(1), p(A), p(F1), p(F2), p(B), anchor(2));
		assertLines(compared(newer, older), "kept " + text(anchor(1)), "DEL [-" + A + "-]", "kept " + F1, "kept " + F2, "kept [+" + A + " +]" + B, "kept " + text(anchor(2)));
		String longer = A.replace(".", "") + " " + C.replace(".", "").toLowerCase() + " " + D.replace(".", "").toLowerCase() + "."; // one sentence of 30 words
		assertLines(compared(body(anchor(1), p(F1), p(F2), p(longer + " " + B), anchor(2)), body(anchor(1), p(longer), p(F1), p(F2), p(B), anchor(2))),
				"kept " + text(anchor(1)), "DEL {FS 1}[<" + longer + "<]{FE 1}", "kept " + F1, "kept " + F2, "kept {TS 1}[>" + longer + ">]{TE 1}[+ +]" + B, "kept " + text(anchor(2)));
		MoveMarkup.wholeToStart = false;
		assertLines(compared(newer, older), "kept " + text(anchor(1)), "DEL {FS 1}[<" + A + "<]{FE 1}", "kept " + F1, "kept " + F2, "kept {TS 1}[>" + A + ">]{TE 1}[+ +]" + B, "kept " + text(anchor(2)));
	}

	/**
	 * Round w18's tail18 (and w16's R7): a paragraph's last sentences, holding more than what stays of it, moved to end
	 * a paragraph further on.  The paragraph is split before them (the first part's mark inserted), they move as a
	 * paragraph with the mark, and the paragraph they join is merged with them (its mark deleted).
	 */
	@Test public void aLastSentenceHeavierThanTheRestIsSplitOffMovedAndMerged() throws Exception {
		String tail = B + " " + C; // 20 words after A's 10
		List<String> view = compared(body(anchor(1), p(A), p(F1), p(F2), p(D + " " + tail), anchor(2)), body(anchor(1), p(A + " " + tail), p(F1), p(F2), p(D), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "INS " + A, "MOVEFROM {FS 1}[< " + tail + "<]", "{FE 1}", "kept " + F1, "kept " + F2, "DEL " + D,
				"MOVETO {TS 1}[> " + tail + ">]", "{TE 1}", "kept " + text(anchor(2)));
		// TN: to a paragraph of its own: the space which joined it is deleted where it was
		view = compared(body(anchor(1), p(A), p(F1), p(F2), p(tail), anchor(2)), body(anchor(1), p(A + " " + tail), p(F1), p(F2), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "INS " + A + "[- -]", "MOVEFROM {FS 1}[<" + tail + "<]", "{FE 1}", "kept " + F1, "kept " + F2,
				"MOVETO {TS 1}[>" + tail + ">]", "{TE 1}", "kept " + text(anchor(2)));
	}

	/** T10_10: a last sentence no longer than the rest is deleted at one end and inserted at the other, as before */
	@Test public void aLastSentenceNoHeavierThanTheRestIsNotSplitOff() throws Exception {
		String head = A + " " + C;
		List<String> view = compared(body(anchor(1), p(head), p(F1), p(F2), p(D + " " + F3 + " " + B), anchor(2)), body(anchor(1), p(head + " " + B), p(F1), p(F2), p(D + " " + F3), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "kept " + head + "[- " + B + "-]", "kept " + F1, "kept " + F2, "kept " + D + " " + F3 + "[+ " + B + "+]", "kept " + text(anchor(2)));
	}

	/**
	 * T10_40: split off, the part takes its place in the alignment as any paragraph: holding more than the paragraphs
	 * between it and the one it joins, it stays, and they move to stand before it, the range going on into the
	 * paragraph they end in.
	 */
	@Test public void aSplitOffPartHeavierThanWhatItPassesStays() throws Exception {
		String tail = B + " " + C + " " + D + " " + F3; // 40 words or so, against two short paragraphs and N
		String s1 = "Shorter one here.", s2 = "Shorter two here.", n = "Nearby text ends.";
		List<String> view = compared(body(anchor(1), p(A), p(s1), p(s2), p(n + " " + tail), anchor(2)), body(anchor(1), p(A + " " + tail), p(s1), p(s2), p(n), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "INS " + A, "MOVETO {TS 1}[>" + s1 + ">]", "MOVETO [>" + s2 + ">]", "kept [>" + n + ">]{TE 1} " + tail,
				"MOVEFROM {FS 1}[<" + s1 + "<]", "MOVEFROM [<" + s2 + "<]", "DEL [<" + n + "<]{FE 1}", "kept " + text(anchor(2)));
	}

	/** T4: two cells' texts swapped: each cell's paragraph holds the other's text moved in, written first, and its own moved out */
	@Test public void twoCellsSwappedMoveAndWhatIsMovedInIsWrittenFirst() throws Exception {
		List<String> view = compared(body(anchor(1), tbl(p(B), p(A)), anchor(2)), body(anchor(1), tbl(p(A), p(B)), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "c1 | kept {TS 1}[>" + B + ">]{FS 2}{TE 1}[<" + A + "<]{FE 2}", "c2 | kept {TS 2}[>" + A + ">]{FS 1}{TE 2}[<" + B + "<]{FE 1}",
				"kept " + text(anchor(2)));
	}

	/** Rounds w11 to w13: a paragraph cut to its first sentence where Word pairs neither (the paragraph before it edited): deleted and inserted, the sentence no move */
	@Test public void inOneChangedRangeWhatIsDeletedAndInsertedWholeIsNoMove() throws Exception {
		List<String> view = compared(body(anchor(1), p(F1.replace("stands", "stood")), p("Lefadu tovili."), anchor(2)),
				body(anchor(1), p(F1), p("Lefadu tovili. " + A + " " + B + " " + C + " " + D), anchor(2)));
		assertFalse(view.toString(), view.toString().contains("{FS"));
	}

	/**
	 * A paragraph and the page-break paragraph before it, both in the newer twice (the second a copy added after
	 * them): each stays with the first of the two, and the copy is inserted.  The alignment by weight took, of two
	 * newer occurrences as heavy, the later: the older's paragraph (its link a w:hyperlink) was then paired with the
	 * copy (its link a field), the first occurrence inserted whole, and the pair's script, which misnested, written
	 * whole by the guard, where with moves off the paragraph was diffed finely against the first.  (From a pair of
	 * the wider validity corpus, rewritten with invented text: probe archive, guard-p6.)
	 */
	@Test public void ofTwoTheSameInTheNewerTheFirstIsTheOneKept() throws Exception {
		String page = "<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>";
		String link = "<w:rPr><w:color w:val=\"2563EB\"/><w:u w:val=\"single\"/></w:rPr>";
		String older = "<w:p>" + r("Quam ") + "<w:hyperlink w:anchor=\"there\"><w:r>" + link + "<w:t>abcd/Efghijk.lm</w:t></w:r></w:hyperlink>"
				+ r(" qwerty asdfghj z xcvb nmlkjhg poiu ytrewqa sdf ghjklz Xcv.") + "</w:p>";
		String newer = "<w:p>" + r("Quam         ") + "<w:hyperlink w:anchor=\"there\"><w:r>" + link + "<w:t xml:space=\"preserve\">abcd/Efghijk.lm           </w:t></w:r></w:hyperlink>"
				+ r("qwerty asdfghj z xcvb nmlkjhg poiu ytrewqa sdf ghjklz Xcv.         ") + "</w:p>";
		String copy = "<w:p>" + r("Quam         ") + "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\">HYPERLINK \\l \"there\"</w:instrText></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r>" + link + "<w:t xml:space=\"preserve\">abcd/Efghijk.lm           </w:t></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>" + r("qwerty asdfghj z xcvb nmlkjhg poiu ytrewqa sdf ghjklz Xcv.         ") + "</w:p>";
		final List<String> warned = new ArrayList<String>();
		org.slf4j.Logger was = Docx4jDriver.log;
		Docx4jDriver.log = (org.slf4j.Logger) java.lang.reflect.Proxy.newProxyInstance(MovesAsWordComparesTest.class.getClassLoader(),
				new Class<?>[] { org.slf4j.Logger.class }, new java.lang.reflect.InvocationHandler() {
					public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
						if (method.getName().startsWith("is")) return Boolean.FALSE;
						if (method.getName().equals("warn")) warned.add(String.valueOf(args[0]));
						return null;
					}
				});
		String redline;
		try {
			// (a w:hyperlink is written with the two documents' relationships at hand)
			StringWriter sw = new StringWriter();
			Differencer d = new Differencer();
			d.setRelsDiffIdentifier("X");
			d.diff(body(page, newer, page, copy), body(page, older), new StreamResult(sw), "test", GoldenOutputTest.fixedDate(),
					WordprocessingMLPackage.createPackage().getMainDocumentPart().getRelationshipsPart(),
					WordprocessingMLPackage.createPackage().getMainDocumentPart().getRelationshipsPart());
			redline = sw.toString();
		} finally {
			Docx4jDriver.log = was;
		}
		assertEquals("the guard's lines", new ArrayList<String>(), warned);
		// the older's two paragraphs are the newer's first two; the copy is two paragraphs inserted, the last mark aside
		List<String> view = view(redline);
		assertEquals(view.toString(), 4, view.size());
		assertEquals("kept ", view.get(0));
		assertEquals("INS Quam[+        +] [- -]qwerty asdfghj z xcvb nmlkjhg poiu ytrewqa sdf ghjklz Xcv.[+         +]", view.get(1));
		assertEquals("INS ", view.get(2));
		assertTrue(view.toString(), view.get(3).startsWith("kept [+Quam         abcd/Efghijk.lm"));
		assertFalse(redline, redline.contains("<w:delText xml:space=\"preserve\">Quam"));
	}

	// ------------------------------------------------------------------ the order of each document's paragraphs

	/**
	 * Each document's paragraphs stand in the redline in that document's order, whatever they are (moved, deleted,
	 * inserted, kept): rejecting gives the older's paragraphs in the older's order, accepting the newer's in the
	 * newer's ({@link #compared} checks both).  A moved-from paragraph with a deleted paragraph after it, and
	 * something inserted at their place, was written after the deleted one (to stand after the insertion, as Word
	 * writes a moved-from alone), and rejecting gave the two the wrong way round.
	 */
	@Test public void aMovedFromParagraphStaysBeforeWhatIsDeletedAfterIt() throws Exception {
		String label = "With a copy to here:", gone = "Zzzzz yyyyy xxxxx wwwww vvvvv uuuuu ttttt sssss rrrrr qqqqq.", come = "Mmmmm nnnnn ooooo ppppp.";
		List<String> view = compared(body(anchor(1), p(come), p(F1), p(F2), p(label), anchor(2)), body(anchor(1), p(label), p(gone), p(F1), p(F2), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "MOVEFROM {FS 1}[<" + label + "<]", "{FE 1}", "DEL [-" + gone + "-]", "INS [+" + come + "+]", "kept " + F1, "kept " + F2,
				"MOVETO {TS 1}[>" + label + ">]", "{TE 1}", "kept " + text(anchor(2)));
		// and with nothing deleted after it, it is written after the insertion still (C1)
		view = compared(body(anchor(1), p(come), p(F1), p(F2), p(label), anchor(2)), body(anchor(1), p(gone), p(label), p(F1), p(F2), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "DEL [-" + gone + "-]", "INS [+" + come + "+]", "MOVEFROM {FS 1}[<" + label + "<]", "{FE 1}", "kept " + F1, "kept " + F2,
				"MOVETO {TS 1}[>" + label + ">]", "{TE 1}", "kept " + text(anchor(2)));
	}

	/** The same at a body's end, with no paragraph around the three: older M, D, K; newer I, K, M */
	@Test public void aMovedFromParagraphStaysBeforeWhatIsDeletedAfterItAtABodysEnd() throws Exception {
		String label = "With a copy to here:", gone = "Zzzzz yyyyy xxxxx wwwww vvvvv uuuuu ttttt sssss rrrrr.", come = "Mmmmm nnnnn ooooo ppppp qqqqq rrrrr sssss.";
		List<String> view = compared(body(p(come), p(A), p(label)), body(p(label), p(gone), p(A)));
		assertEquals(view.toString(), 5, view.size());
		assertTrue(view.toString(), view.get(0).contains("[<" + label + "<]") && view.get(1).equals("DEL [-" + gone + "-]") && view.get(2).equals("INS [+" + come + "+]"));
	}

	/**
	 * The side holding more text stays, whatever stands beside it: older A (15 words), B (4), C (26, sharing words with
	 * A), E; newer B, A, E.  A is kept and B moves before it.  Weighed as an edited neighbour of the kept B, A had
	 * counted with C, which is alike, and so the four-word B stayed and A moved: a paragraph the other document
	 * has as it is is no edited form of another.
	 */
	@Test public void aParagraphInBothIsNotWeighedAsAnothersEditedForm() throws Exception {
		String a = "Alban berol cadiz dorne elmar fosca girta holme ivrea jurat kelso lumen mirza norba oswin.";
		String b = "Short one of four.";
		String c = "Alban berol cadiz dorne elmar fosca girta holme ivrea jurat kelso lumen mirza norba oswin pradu quila rhone salva tigre ulmer varna welby xenia yarde zoran.";
		String e = "Egbert farol gamma hindo istra jowel kappa.";
		List<String> view = compared(body(anchor(1), p(b), p(a), p(e), anchor(2)), body(anchor(1), p(a), p(b), p(c), p(e), anchor(2)));
		assertLines(view, "kept " + text(anchor(1)), "MOVETO {TS 1}[>" + b + ">]", "{TE 1}", "kept " + a, "MOVEFROM {FS 1}[<" + b + "<]", "{FE 1}", "DEL [-" + c + "-]", "kept " + e,
				"kept " + text(anchor(2)));
	}

	/**
	 * Random rearrangements of a document's paragraphs (blocks moved, paragraphs deleted, inserted, edited, copied,
	 * emptied, sentences carried from one to another): every redline round-trips, each side's paragraphs in order.
	 */
	@Test(timeout = 300000) public void randomRearrangementsRoundTrip() throws Exception {
		java.util.Random random = new java.util.Random(20261206L);
		for (int round = 0, rounds = Integer.getInteger("moves.rounds", 250); round < rounds; round++) {
			List<String> older = new ArrayList<String>();
			int n = 4 + random.nextInt(10);
			for (int i = 0; i < n; i++) older.add(randomParagraph(random, round * 100 + i));
			List<String> newer = new ArrayList<String>(older);
			for (int edits = 1 + random.nextInt(4); edits > 0; edits--) {
				int at = random.nextInt(newer.size()), kind = random.nextInt(8);
				if (kind == 0 && newer.size() > 2) {
					newer.remove(at);
				} else if (kind == 1) {
					newer.add(at, randomParagraph(random, round * 100 + 50 + edits));
				} else if (kind == 2) {
					newer.set(at, newer.get(at).replaceFirst(" [a-z]+ ", " changed "));
				} else if (kind == 3) {
					newer.add(random.nextInt(newer.size() + 1), newer.get(at)); // a copy
				} else if (kind == 4) {
					newer.add(at, "");
				} else if (kind == 5 && newer.get(at).contains(". ")) {
					// its last sentence carried to the end of another paragraph
					String t = newer.get(at);
					int cut = t.lastIndexOf(". ") + 1, to = random.nextInt(newer.size());
					if (to != at && !newer.get(to).isEmpty()) {
						newer.set(to, newer.get(to) + t.substring(cut));
						newer.set(at, t.substring(0, cut));
					}
				} else {
					// a block of one to three moved
					int length = Math.min(1 + random.nextInt(3), newer.size() - at);
					List<String> block = new ArrayList<String>(newer.subList(at, at + length));
					for (int k = 0; k < length; k++) newer.remove(at);
					newer.addAll(random.nextInt(newer.size() + 1), block);
				}
			}
			if (newer.isEmpty()) newer.add("");
			String[] o = new String[older.size()], nw = new String[newer.size()];
			for (int i = 0; i < o.length; i++) o[i] = p(older.get(i));
			for (int i = 0; i < nw.length; i++) nw[i] = p(newer.get(i));
			try {
				compared(body(nw), body(o));
			} catch (AssertionError e) {
				throw new AssertionError("round " + round + ": older " + older + "\nnewer " + newer + "\n" + e.getMessage(), e);
			}
		}
	}

	/** One to three sentences of made-up words, each paragraph's its own; now and then a short label */
	static String randomParagraph(java.util.Random random, int id) {
		if (random.nextInt(8) == 0) return "Label w" + id + "x:";
		StringBuilder s = new StringBuilder();
		for (int sentence = 1 + random.nextInt(3), k = 0; k < sentence; k++) {
			if (k > 0) s.append(' ');
			int words = 3 + random.nextInt(9);
			for (int w = 0; w < words; w++) {
				String word = "w" + id + (char) ('a' + k) + (char) ('a' + w);
				s.append(w == 0 ? "W" + word.substring(1) : " " + word);
			}
			s.append('.');
		}
		return s.toString();
	}

	// ------------------------------------------------------------------ delimiters (T1, T2)

	/** K1, K0: a paragraph's last sentence deleted: after an edit earlier in it, the last full stop is kept; alone, the earlier one */
	@Test public void theLastFullStopIsKeptAfterAnEarlierChange() throws Exception {
		List<String> view = compared(body(anchor(1), p(A.replace("dorne", "dunno")), anchor(2)), body(anchor(1), p(A + " " + B), anchor(2)));
		assertEquals("kept Alban berol cadiz [-dorne-][+dunno+] elmar fosca girta holme ivrea jurat[-. " + B.substring(0, B.length() - 1) + "-].", view.get(1));
		view = compared(body(anchor(1), p(A), anchor(2)), body(anchor(1), p(A + " " + B), anchor(2)));
		assertEquals("kept " + A + "[- " + B + "-]", view.get(1));
	}

	/** K5: after an edit earlier in the paragraph, a phrase deleted takes the space before it; alone, the space after */
	@Test public void theSpaceBeforeAPhraseAfterAnEarlierChange() throws Exception {
		String older = "Alban berol cadiz dorne elmar fosca zogedi guvoke fopebo girta holme ivrea jurat.";
		List<String> view = compared(body(anchor(1), p(older.replace("zogedi guvoke fopebo ", "").replace("berol", "burol")), anchor(2)), body(anchor(1), p(older), anchor(2)));
		assertEquals("kept Alban [-berol-][+burol+] cadiz dorne elmar fosca[- zogedi guvoke fopebo-] girta holme ivrea jurat.", view.get(1));
		view = compared(body(anchor(1), p(older.replace("zogedi guvoke fopebo ", "")), anchor(2)), body(anchor(1), p(older), anchor(2)));
		assertEquals("kept Alban berol cadiz dorne elmar fosca [-zogedi guvoke fopebo -]girta holme ivrea jurat.", view.get(1));
	}

	// ------------------------------------------------------------------ the switch, the guard, the time

	/** Moves off: a deletion and an insertion, and the alignment as it was (of two swapped, the other stays) */
	@Test public void withMovesOffTheRedlineIsAsItWas() throws Exception {
		Body newer = body(anchor(1), p(B), p(A), anchor(2)), older = body(anchor(1), p(A), p(B), anchor(2));
		List<String> view = compared(newer, older, false);
		assertLines(view, "kept " + text(anchor(1)), "DEL [-" + A + "-]", "kept " + B, "INS [+" + A + "+]", "kept " + text(anchor(2)));
		assertFalse(redline(newer, older, false).contains("move"));
		assertTrue(new Differencer().isCompareMoves());
	}

	/** A redline which holds moves already is left alone, and one with nothing inserted too */
	@Test public void theGuardLeavesWhatItCannotRewrite() throws Exception {
		String xml = "<w:body " + NS + "><w:p><w:moveFromRangeStart w:id=\"1\" w:name=\"move1\"/><w:moveFrom w:id=\"2\">" + r("x") + "</w:moveFrom><w:moveFromRangeEnd w:id=\"1\"/></w:p>"
				+ "<w:p><w:del w:id=\"3\"><w:r><w:delText>Alban berol.</w:delText></w:r></w:del></w:p><w:p><w:ins w:id=\"4\">" + r("Alban berol.") + "</w:ins></w:p></w:body>";
		org.w3c.dom.Document doc = parse(xml).getOwnerDocument();
		assertEquals(0, MoveMarkup.apply(doc));
		doc = parse("<w:body " + NS + "><w:p><w:del w:id=\"3\"><w:r><w:delText>Alban berol.</w:delText></w:r></w:del>" + r("kept") + "</w:p></w:body>").getOwnerDocument();
		assertEquals(0, MoveMarkup.apply(doc));
		doc = parse("<w:body " + NS + "><w:p><w:del w:id=\"3\"><w:r><w:delText>Alban berol. </w:delText></w:r></w:del>" + r("Kept text.") + "<w:ins w:id=\"4\">" + r(" Alban berol.") + "</w:ins></w:p></w:body>")
				.getOwnerDocument();
		assertEquals(1, MoveMarkup.apply(doc));
	}

	/** 3,000 paragraphs, 300 of them moved to the end: matched by hash, not each against each */
	@Test(timeout = 120000) public void manyParagraphsManyMoved() throws Exception {
		List<String> older = new ArrayList<String>(), kept = new ArrayList<String>(), moved = new ArrayList<String>();
		for (int i = 0; i < 3000; i++) {
			String p = p("Paragraph " + i + " holds words of its own: w" + i + "a w" + i + "b w" + i + "c, and ends.");
			older.add(p);
			(i % 10 == 3 ? moved : kept).add(p);
		}
		kept.addAll(moved);
		long t0 = System.currentTimeMillis();
		String redline = redline(body(kept.toArray(new String[0])), body(older.toArray(new String[0])), null);
		long ms = System.currentTimeMillis() - t0;
		System.out.println("MovesAsWordComparesTest: 3,000 paragraphs, 300 moved: " + ms + " ms");
		wellMade(redline);
		// 300 ranges each way: together where they arrive, but each alone where it left
		assertEquals(Arrays.asList(300, 300), Arrays.asList(redline.split("<w:moveFromRangeStart ", -1).length - 1, redline.split("<w:moveToRangeStart ", -1).length - 1));
	}
}
