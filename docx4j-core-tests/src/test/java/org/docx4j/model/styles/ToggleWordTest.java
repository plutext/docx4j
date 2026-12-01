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
package org.docx4j.model.styles;

import static org.junit.Assert.assertEquals;

import java.io.InputStream;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import org.docx4j.TextUtils;
import org.docx4j.model.PropertyResolver;
import org.docx4j.model.text.Inspect;
import org.docx4j.model.text.InspectFinding;
import org.docx4j.model.text.TextBlock;
import org.docx4j.model.text.TextCell;
import org.docx4j.model.text.TextOptions;
import org.docx4j.model.text.TextRow;
import org.docx4j.model.text.TextRun;
import org.docx4j.model.text.Texts;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.ResourceUtils;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.RPr;
import org.junit.Test;

/**
 * Toggle properties at several levels of the style hierarchy (ECMA-376-1 17.7.3) against Word: the portfolio's round
 * toggle-w1 (1 December 2026, {@code styles/toggle-w1/}, its README the cases and Word's readings).  Each style level
 * (table, paragraph, character) switches a toggle it sets on, a basedOn chain counts once, a level setting it false
 * changes nothing, direct formatting sets it outright, and an "on" in {@code w:docDefaults} is never switched off by
 * the styles.  docx4j's {@code PropertyResolver}, the text model (which reads a cell in its table context since
 * 17.3.8: before, T09 to T12 came out inverted) and the inspector (through the resolver since 17.3.8, CR-050 phase 6)
 * each give Word's reading for every case.
 */
public class ToggleWordTest {

	/** The tokens Word hides (absent from its PDF's text), of both probes */
	private static final TreeSet<String> WORD_HIDDEN = new TreeSet<String>(Arrays.asList(
			"T00_DIRECT_HIDDEN", "T02_P_ONLY", "T03_C_ONLY", "T04_C_CHAIN", "T05_P_CHAIN", "T06_P_C_DIRECT_ON",
			"T08_P_C_FALSE", "T10_TBL_ONLY", "T12_TBL_P_C",
			"D01_DEFAULTS_ONLY", "D02_DEFAULTS_AND_P", "D03_DEFAULTS_AND_C", "D04_DEFAULTS_P_C"));

	/** Every token of both probes: those Word hides and those it shows */
	private static final TreeSet<String> ALL = new TreeSet<String>(Arrays.asList(
			"T00_DIRECT_HIDDEN", "T01_P_AND_C", "T02_P_ONLY", "T03_C_ONLY", "T04_C_CHAIN", "T05_P_CHAIN",
			"T06_P_C_DIRECT_ON", "T07_P_DIRECT_OFF", "T08_P_C_FALSE", "T09_TBL_AND_P", "T10_TBL_ONLY", "T11_TBL_AND_C",
			"T12_TBL_P_C", "D01_DEFAULTS_ONLY", "D02_DEFAULTS_AND_P", "D03_DEFAULTS_AND_C", "D04_DEFAULTS_P_C",
			"D05_DEFAULTS_DIRECT_OFF"));

	private static WordprocessingMLPackage load(String name) throws Exception {
		try (InputStream is = ResourceUtils.getResource("styles/toggle-w1/" + name)) {
			return WordprocessingMLPackage.load(is);
		}
	}

	/** The text model: every token, read with hidden text kept, marked hidden as Word hides it. */
	@Test
	public void theTextModelHidesAsWord() throws Exception {
		TreeSet<String> hidden = new TreeSet<String>(), seen = new TreeSet<String>();
		for (String name : new String[] { "tg1-styles.docx", "tg2-defaults.docx" }) {
			for (TextBlock b : Texts.of(load(name), new TextOptions().hidden(true)).blocks()) collect(b, hidden, seen);
		}
		assertEquals(ALL, new TreeSet<String>(intersect(seen, ALL)));
		assertEquals(WORD_HIDDEN, hidden);
	}

	private static void collect(TextBlock b, TreeSet<String> hidden, TreeSet<String> seen) {
		// a shown token is joined with its label in one run (the same formatting); a hidden one is a run of its own
		for (TextRun r : b.getRuns()) {
			String t = r.getText() == null ? "" : r.getText();
			for (String token : ALL) {
				if (!t.contains(token)) continue;
				seen.add(token);
				if (r.isHidden()) hidden.add(token);
			}
		}
		for (TextRow row : b.getRows()) for (TextCell c : row.getCells()) for (TextBlock x : c.getBlocks()) collect(x, hidden, seen);
	}

	private static TreeSet<String> intersect(TreeSet<String> a, TreeSet<String> b) {
		TreeSet<String> out = new TreeSet<String>(a);
		out.retainAll(b);
		return out;
	}

	/** The inspector: its text.hidden findings are Word's hidden tokens. */
	@Test
	public void theInspectorFindsWhatWordHides() throws Exception {
		TreeSet<String> hidden = new TreeSet<String>();
		for (String name : new String[] { "tg1-styles.docx", "tg2-defaults.docx" }) {
			for (InspectFinding f : Inspect.of(load(name)).findings()) {
				if ("text.hidden".equals(f.getKind()) && f.getExcerpt() != null) hidden.add(f.getExcerpt().trim());
			}
		}
		assertEquals(WORD_HIDDEN, hidden);
	}

	/** The resolver: w:strike and w:b toggle across the paragraph and character styles, w:dstrike doesn't. */
	@Test
	public void strikeAndBoldToggleDoubleStrikeDoesnt() throws Exception {
		WordprocessingMLPackage pkg = load("tg1-styles.docx");
		PropertyResolver pr = pkg.getMainDocumentPart().getPropertyResolver();
		Map<String, String> got = new TreeMap<String, String>();
		for (Object o : pkg.getMainDocumentPart().getContent()) {
			if (!(o instanceof P)) continue;
			P p = (P) o;
			for (Object c : p.getContent()) {
				if (!(c instanceof R)) continue;
				R r = (R) c;
				String t = TextUtils.getText(r).trim();
				if (!t.matches("[SB]0\\d_.*")) continue;
				RPr e = pr.getEffectiveRPr(r.getRPr(), p.getPPr());
				got.put(t, on(e.getStrike()) + " " + on(e.getDstrike()) + " " + on(e.getB()));
			}
		}
		Map<String, String> word = new TreeMap<String, String>();
		word.put("S01_STRIKE_P_AND_C", "off off off"); // not struck
		word.put("S02_STRIKE_P_ONLY", "on off off");
		word.put("S03_DSTRIKE_P_AND_C", "off on off"); // double-struck: no toggle
		word.put("S04_DSTRIKE_P_ONLY", "off on off");
		word.put("B01_BOLD_P_AND_C", "off off off"); // not bold
		word.put("B02_BOLD_P_ONLY", "off off on");
		assertEquals(word, got);
	}

	private static String on(BooleanDefaultTrue b) {
		return b != null && b.isVal() ? "on" : "off";
	}
}
