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
package org.docx4j.model.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * What the inspector says is in an output ({@link InspectFinding#isIn}) is in the text the text model writes, and what it
 * says isn't, isn't (WD REQ-905, REQ-408): over the revision and extraction fixtures, each view, with hidden text and
 * without. The check docx4j-core-ts made of its port, which found what the expected tables had not (29 December 2026).
 * Two gaps it found are known, and no fixture here has either (CR-046 section 12): text joined into a table's first cell,
 * hidden or not by the cell's table style; and a deleted run that is also hidden.
 */
public class InspectMembershipTest {

	private static final Set<String> KINDS = new HashSet<String>(Arrays.asList(InspectFinding.TEXT_HIDDEN, InspectFinding.PARAGRAPH_HIDDEN,
			InspectFinding.REVISION_DELETED, InspectFinding.TEXT_TINY, InspectFinding.TEXT_NEAR_BACKGROUND, InspectFinding.TEXT_WEB_HIDDEN));

	private static String letters(String s) {
		return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
	}

	private static int count(String text, String of) {
		int n = 0;
		for (int i = text.indexOf(of); i >= 0; i = text.indexOf(of, i + 1)) n++;
		return n;
	}

	private static TextOptions options(TextView view, boolean hidden) {
		return TextOptions.of(view).hidden(hidden).include(TextOptions.Include.HEADERS, TextOptions.Include.FOOTERS);
	}

	@Test
	public void whatIsSaidToBeInTheTextIs() throws Exception {
		List<String> wrong = new ArrayList<String>();
		int checked = 0;
		for (Path f : ViewAgreementTest.fixtures()) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.load(f.toFile());
			List<InspectFinding> findings = new ArrayList<InspectFinding>();
			for (InspectFinding x : Inspect.of(pkg).findings()) {
				if (KINDS.contains(x.getKind()) && x.getLocation().getChain().isEmpty() && !x.isExcerptCut() && letters(x.getExcerpt()).length() >= 5) findings.add(x);
			}
			if (findings.isEmpty()) continue;
			String most = letters(Texts.plainText(pkg, options(TextView.MARKUP, true)));
			for (TextView view : TextView.values()) {
				for (boolean hidden : new boolean[] { false, true }) {
					TextOptions o = options(view, hidden);
					String text = letters(Texts.plainText(pkg, o));
					for (InspectFinding x : findings) {
						String excerpt = letters(x.getExcerpt());
						if (count(most, excerpt) != 1) continue; // can't be told from other text
						// the same text in two findings (a text box's two versions, one of them read) is in if either is
						boolean in = false;
						for (InspectFinding same : findings) in |= letters(same.getExcerpt()).equals(excerpt) && same.isIn(o, Inspection.Format.PLAIN, null);
						checked++;
						if (in != text.contains(excerpt)) {
							wrong.add(f.getFileName() + " " + x.getKind() + " " + x.getExcerpt() + ": " + view + (hidden ? ", hidden: true" : "")
									+ ", said " + (in ? "in" : "out"));
						}
					}
				}
			}
		}
		assertTrue("checked " + checked, checked > 500);
		assertEquals(wrong.size() + " of " + checked + ":\n" + String.join("\n", wrong), 0, wrong.size());
	}
}
