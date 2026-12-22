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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * {@link Compare}, the command-line compare: one pair, or pairs read from standard input (--batch), each redline the
 * same as the pair compared in a process of its own.
 */
public class CompareCommandTest {

	@Rule
	public TemporaryFolder folder = new TemporaryFolder();

	static final String F1 = MovesAsWordComparesTest.F1, F2 = MovesAsWordComparesTest.F2, F3 = MovesAsWordComparesTest.F3;
	static final String A = MovesAsWordComparesTest.A;

	/** A docx of these paragraphs */
	private File docx(String name, String... paragraphs) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		for (String p : paragraphs) pkg.getMainDocumentPart().addParagraphOfText(p);
		File f = new File(folder.getRoot(), name);
		pkg.save(f);
		return f;
	}

	/** One run of the command: its exit status, standard output and standard error */
	private static final class Run {
		int status;
		String out, err;
	}

	private static Run run(String stdin, String... args) {
		ByteArrayOutputStream out = new ByteArrayOutputStream(), err = new ByteArrayOutputStream();
		Run r = new Run();
		r.status = Compare.run(args, new ByteArrayInputStream(stdin.getBytes(StandardCharsets.UTF_8)),
				new PrintStream(out, true), new PrintStream(err, true));
		r.out = new String(out.toByteArray(), StandardCharsets.UTF_8);
		r.err = new String(err.toByteArray(), StandardCharsets.UTF_8);
		return r;
	}

	private static Map<String, byte[]> parts(File docx) throws IOException {
		Map<String, byte[]> parts = new TreeMap<>();
		try (ZipFile zip = new ZipFile(docx)) {
			for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements(); ) {
				ZipEntry entry = e.nextElement();
				parts.put(entry.getName(), zip.getInputStream(entry).readAllBytes());
			}
		}
		return parts;
	}

	private static String documentXml(File docx) throws IOException {
		return new String(parts(docx).get("word/document.xml"), StandardCharsets.UTF_8);
	}

	private static void assertSameParts(File expected, File actual) throws IOException {
		Map<String, byte[]> e = parts(expected), a = parts(actual);
		assertEquals(e.keySet(), a.keySet());
		for (String name : e.keySet()) assertArrayEquals(name, e.get(name), a.get(name));
	}

	@Test
	public void onePairWritesTheRedline() throws Exception {
		File older = docx("older.docx", "The quick brown fox.", F1);
		File newer = docx("newer.docx", "The quick red fox.", F1);
		File out = new File(folder.getRoot(), "redline.docx");
		Run r = run("", older.getPath(), newer.getPath(), out.getPath());
		assertEquals(r.err, Compare.OK, r.status);
		assertEquals("", r.out);
		String xml = documentXml(out);
		assertTrue(xml, xml.matches("(?s).*<w:del [^>]*w:author=\"docx4j\".*>brown</w:delText>.*"));
		assertTrue(xml, xml.matches("(?s).*<w:ins [^>]*w:author=\"docx4j\".*>red</w:t>.*"));
		// Word for Windows: the deletion first
		assertTrue(xml, xml.indexOf(">brown<") < xml.indexOf(">red<"));
		// nothing left beside it
		assertEquals(Arrays.asList("newer.docx", "older.docx", "redline.docx"), sorted(folder.getRoot().list()));
		// and it loads
		WordprocessingMLPackage.load(out);
	}

	private static java.util.List<String> sorted(String[] names) {
		Arrays.sort(names);
		return Arrays.asList(names);
	}

	@Test
	public void theOptionsReachTheRedline() throws Exception {
		File older = docx("older.docx", "The quick brown fox.", F1, F2, F3, A);
		File newer = docx("newer.docx", A, "The quick red fox.", F1, F2, F3);
		File out = new File(folder.getRoot(), "redline.docx");

		Run r = run("", "--target", "mac", "--author", "Jane Roe", "--date=2026-12-22T09:00:00Z", older.getPath(), newer.getPath(), out.getPath());
		assertEquals(r.err, Compare.OK, r.status);
		String xml = documentXml(out);
		assertTrue(xml, xml.contains("w:author=\"Jane Roe\"") && !xml.contains("w:author=\"docx4j\""));
		assertTrue(xml, xml.contains("w:date=\"2026-12-22T09:00:00Z\""));
		// Word for Mac: the insertion first
		assertTrue(xml, xml.indexOf(">red<") < xml.indexOf(">brown<"));
		// moves on, as docx4j.properties leaves them
		assertTrue(xml, xml.contains("<w:moveFrom ") && xml.contains("<w:moveTo "));

		r = run("", "--no-moves", older.getPath(), newer.getPath(), out.getPath());
		assertEquals(r.err, Compare.OK, r.status);
		xml = documentXml(out);
		assertFalse(xml, xml.contains("<w:moveFrom ") || xml.contains("<w:moveTo "));
		assertTrue(xml, xml.indexOf(">brown<") < xml.indexOf(">red<"));
	}

	@Test
	public void batchComparesEachPairAsAProcessOfItsOwnWould() throws Exception {
		File older1 = docx("older1.docx", "The quick brown fox.", F1, F2, F3, A);
		File newer1 = docx("newer1.docx", A, "The quick red fox.", F1, F2, F3);
		File older2 = docx("older2.docx", "One two three.", F1);
		File newer2 = docx("newer2.docx", "One three four.", F1, "Added at the end.");
		File alone = new File(folder.getRoot(), "alone.docx");
		assertEquals(Compare.OK, run("", older2.getPath(), newer2.getPath(), alone.getPath()).status);

		File out1 = new File(folder.getRoot(), "out1.docx"), out2 = new File(folder.getRoot(), "out2.docx");
		File missing = new File(folder.getRoot(), "missing.docx"), notWritten = new File(folder.getRoot(), "not-written.docx");
		String pairs = String.join("\n",
				older1 + "\t" + newer1 + "\t" + out1,
				missing + "\t" + newer1 + "\t" + notWritten,
				"",
				"just\ttwo",
				older2 + "\t" + newer2 + "\t" + out2) + "\n";
		Run r = run(pairs, "--batch");
		assertEquals(r.out + r.err, Compare.FAILED, r.status);
		String[] lines = r.out.split("\\R");
		assertEquals(r.out, 4, lines.length);
		assertTrue(lines[0], lines[0].matches("ok\t" + java.util.regex.Pattern.quote(out1.getPath()) + "\t\\d+"));
		assertTrue(lines[1], lines[1].startsWith("error\t" + notWritten + "\t"));
		assertTrue(lines[2], lines[2].startsWith("error\tjust two\t"));
		assertTrue(lines[3], lines[3].matches("ok\t" + java.util.regex.Pattern.quote(out2.getPath()) + "\t\\d+"));
		assertTrue(r.err, r.err.contains("not-written.docx not written"));
		assertFalse(notWritten.exists());
		// the second redline is the one its pair gives alone: its change ids start from 1 again
		assertSameParts(alone, out2);
		String xml = documentXml(out2);
		assertTrue(xml, xml.contains("w:id=\"1\""));
	}

	@Test
	public void allWrittenIsZero() throws Exception {
		File older = docx("older.docx", "One two three.");
		File newer = docx("newer.docx", "One three four.");
		Run r = run(older + "\t" + newer + "\t" + new File(folder.getRoot(), "a.docx") + "\n", "--batch");
		assertEquals(r.out + r.err, Compare.OK, r.status);
		assertTrue(r.out, r.out.startsWith("ok\t"));
	}

	@Test
	public void optionsNotUnderstood() throws Exception {
		assertEquals(Compare.USAGE, run("").status);
		assertEquals(Compare.USAGE, run("", "a.docx", "b.docx").status);
		assertEquals(Compare.USAGE, run("", "--target", "linux", "a.docx", "b.docx", "c.docx").status);
		assertEquals(Compare.USAGE, run("", "--date", "yesterday", "a.docx", "b.docx", "c.docx").status);
		assertEquals(Compare.USAGE, run("", "--frobnicate", "a.docx", "b.docx", "c.docx").status);
		assertEquals(Compare.USAGE, run("", "--batch", "a.docx").status);
		Run help = run("", "--help");
		assertEquals(Compare.OK, help.status);
		assertTrue(help.out, help.out.startsWith("usage:"));
		// a pair that can't be read: 1, and why on standard error
		Run failed = run("", "a.docx", "b.docx", new File(folder.getRoot(), "c.docx").getPath());
		assertEquals(Compare.FAILED, failed.status);
		assertTrue(failed.err, failed.err.contains("not written"));
	}
}
