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

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.model.revisions.TrackedChange;
import org.docx4j.model.revisions.TrackedChanges;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * What is tracked inside a field that was itself inserted, in the views (CR-046 section 14, WD REQ-406). Word's form of
 * such a field, its instruction and its end each in a {@code w:ins} and its result plain between them, is one change; the
 * views' plan had none of those inside it. The cases are docx4j-python's.
 */
public class InsertedFieldViewTest {

	private static int id = 10;

	private static String tracked(String kind, String content) {
		return "<w:" + kind + " w:id=\"" + (id++) + "\" w:author=\"A\" w:date=\"2025-01-01T00:00:00Z\">" + content + "</w:" + kind + ">";
	}

	private static String ins(String content) {
		return tracked("ins", content);
	}

	private static String del(String text) {
		return tracked("del", "<w:r><w:delText xml:space=\"preserve\">" + text + " </w:delText></w:r>");
	}

	private static String run(String text) {
		return "<w:r><w:t xml:space=\"preserve\">" + text + " </w:t></w:r>";
	}

	private static String ch(String type) {
		return "<w:r><w:fldChar w:fldCharType=\"" + type + "\"/></w:r>";
	}

	private static String box(String content) {
		return "<w:r><w:pict><v:shape id=\"b\" type=\"#_x0000_t202\" style=\"width:100pt;height:50pt\"><v:textbox><w:txbxContent>"
				+ "<w:p>" + content + "</w:p></w:txbxContent></v:textbox></v:shape></w:pict></w:r>";
	}

	private static String math(String content) {
		return "<m:oMath><m:r><m:t>z</m:t></m:r>" + content + "</m:oMath>";
	}

	private static final String OPEN = ch("begin") + "<w:r><w:instrText xml:space=\"preserve\"> PAGE </w:instrText></w:r>";
	private static final String END = ch("end");

	private static String field(String first, String result, String last) {
		return ins(first) + ch("separate") + result + ins(last);
	}

	/** Each case, with the accepted view's text and the original's. */
	private static Map<String, String[]> cases() {
		Map<String, String[]> m = new LinkedHashMap<String, String[]>();
		m.put("a deletion in a text box", new String[] { field(OPEN, box(run("kept") + del("gone")), END), "a b \nkept \nlast \n", "a b \nlast \n" });
		m.put("an insertion in a text box", new String[] { field(OPEN, box(run("kept") + ins(run("new"))), END), "a b \nkept new \nlast \n", "a b \nlast \n" });
		m.put("a text box in the insertion", new String[] { field(box(run("kept") + del("gone")) + OPEN, run("r"), END), "a r b \nkept \nlast \n", "a b \nlast \n" });
		m.put("an inserted field in a text box in one", new String[] {
				field(OPEN, box(field(OPEN, box(run("kept") + del("gone")), del("gone") + END)), END), null, "a b \nlast \n" });
		m.put("a deletion before the end", new String[] { field(OPEN, run("r"), run("x") + del("gone") + END), "a r x b \nlast \n", "a b \nlast \n" });
		m.put("a deletion after the end", new String[] { field(OPEN, run("r"), END + run("x") + del("gone")), "a r x b \nlast \n", "a b \nlast \n" });
		m.put("a deletion before the field", new String[] { field(run("x") + del("gone") + OPEN, run("r"), END), "a x r b \nlast \n", "a b \nlast \n" });
		m.put("a move from it", new String[] { field(OPEN, run("r"), tracked("moveFrom", run("gone")) + END), "a r b \nlast \n", "a b \nlast \n" });
		m.put("an equation's deletion", new String[] { field(OPEN, math(tracked("del", "<m:r><m:t>gone</m:t></m:r>")), END), "a $z$b \nlast \n", "a $zgone$b \nlast \n" });
		m.put("an equation's insertion", new String[] { field(OPEN, math(tracked("ins", "<m:r><m:t>new</m:t></m:r>")), END), "a $znew$b \nlast \n", "a $z$b \nlast \n" });
		return m;
	}

	private static WordprocessingMLPackage load(String body) throws Exception {
		return MiniDocx.body("<w:p>" + run("a") + body + run("b") + "</w:p><w:p>" + run("last") + "</w:p>").load();
	}

	@Test public void theViewIsItsResolvedCopy() throws Exception {
		for (Map.Entry<String, String[]> e : cases().entrySet()) {
			for (TextView view : new TextView[] { TextView.ACCEPTED, TextView.ORIGINAL }) {
				boolean accepted = view == TextView.ACCEPTED;
				String name = e.getKey() + ", " + view, shown = e.getValue()[accepted ? 1 : 2];
				if (shown != null) assertEquals(name, shown, PlainText.of(Texts.of(load(e.getValue()[0]), TextOptions.of(view))));
				WordprocessingMLPackage copy = load(e.getValue()[0]);
				if (accepted) TrackedChanges.acceptAll(copy);
				else TrackedChanges.rejectAll(copy);
				for (TextOptions o : Arrays.asList(TextOptions.of(view), TextOptions.of(view).fieldCodes(true), TextOptions.of(view).hidden(true),
						TextOptions.of(view).fields(TextOptions.Fields.UPDATE))) {
					assertEquals(name + " " + o.toMap(), PlainText.of(Texts.ofResolved(copy, o)), PlainText.of(Texts.of(load(e.getValue()[0]), o)));
				}
			}
		}
	}

	/** The field is one change to a caller, whatever is in it. */
	@Test public void theChangesListedAreAsTheyWere() throws Exception {
		List<TrackedChange> changes = TrackedChanges.in(load(cases().get("a deletion in a text box")[0]));
		assertEquals(1, changes.size());
		assertEquals(TrackedChange.Kind.FIELD_INSERTION, changes.get(0).getKind());
	}
}
