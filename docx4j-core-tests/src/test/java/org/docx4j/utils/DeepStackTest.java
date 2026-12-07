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
package org.docx4j.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;

import org.docx4j.Docx4jProperties;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.junit.After;
import org.junit.Test;
import org.slf4j.MDC;

/**
 * {@link DeepStack}: the work runs on a thread of its own with the stack the properties give, and the caller gets
 * what it returns or throws, its class loader and logging context carried over and an interrupt kept.
 */
public class DeepStackTest {

	@After
	public void asItWas() {
		Docx4jProperties.getProperties().remove(DeepStack.STACK_KB_PROPERTY);
		Docx4jProperties.getProperties().remove(DeepStack.CALLER_DEPTH_PROPERTY);
		Docx4jProperties.getProperties().remove(XmlParserLimits.MAX_ELEMENT_DEPTH_PROPERTY);
		MDC.clear();
		Thread.interrupted();
	}

	private static int recurse(int n) {
		return n == 0 ? 0 : 1 + recurse(n - 1);
	}

	@Test
	public void theStackIsSizedForTheDepthLimit() {
		assertEquals("4 MB at the default limit of 512", 4L << 20, DeepStack.stackBytes());

		Docx4jProperties.setProperty(XmlParserLimits.MAX_ELEMENT_DEPTH_PROPERTY, "2000");
		assertEquals(2L * 2000 * DeepStack.BYTES_PER_LEVEL, DeepStack.stackBytes());
		Docx4jProperties.setProperty(XmlParserLimits.MAX_ELEMENT_DEPTH_PROPERTY, "100");
		assertEquals("not less than 4 MB", 4L << 20, DeepStack.stackBytes());
		Docx4jProperties.setProperty(XmlParserLimits.MAX_ELEMENT_DEPTH_PROPERTY, "0");
		assertEquals("no limit: 4 MB", 4L << 20, DeepStack.stackBytes());
		Docx4jProperties.setProperty(XmlParserLimits.MAX_ELEMENT_DEPTH_PROPERTY, "10000000");
		assertEquals("not more than 256 MB", 256L << 20, DeepStack.stackBytes());

		Docx4jProperties.setProperty(DeepStack.STACK_KB_PROPERTY, "8192");
		assertEquals(8192L * 1024, DeepStack.stackBytes());
		Docx4jProperties.setProperty(DeepStack.STACK_KB_PROPERTY, "0");
		assertEquals(0, DeepStack.stackBytes());
		Docx4jProperties.setProperty(DeepStack.STACK_KB_PROPERTY, "lots");
		assertEquals("a value which is no number: the default", 256L << 20, DeepStack.stackBytes());
	}

	/**
	 * The work runs on a daemon thread of its own, named for its caller.  (That its stack is the larger one is
	 * DeepStrictLoadTest's to show: a part read there overflows a 1 MB stack.)
	 */
	@Test
	public void theWorkRunsOnAThreadOfItsOwn() throws Exception {
		final Thread caller = Thread.currentThread();
		Thread worker = DeepStack.call("test", () -> Thread.currentThread());
		assertNotSame(caller, worker);
		assertTrue(worker.isDaemon());
		assertEquals(caller.getName() + " (docx4j test)", worker.getName());
		assertFalse("it ends with its work", worker.isAlive());
	}

	@Test
	public void atZeroTheWorkRunsOnTheCallersThread() throws Exception {
		Docx4jProperties.setProperty(DeepStack.STACK_KB_PROPERTY, "0");
		assertSame(Thread.currentThread(), DeepStack.call("test", () -> Thread.currentThread()));
	}

	/** Work started from the thread runs on it: one thread, however the calls nest */
	@Test
	public void nestedWorkRunsOnTheSameThread() throws Exception {
		Thread[] threads = DeepStack.call("outer", () -> new Thread[] { Thread.currentThread(),
				DeepStack.call("inner", () -> Thread.currentThread()) });
		assertNotSame(Thread.currentThread(), threads[0]);
		assertSame(threads[0], threads[1]);
	}

	@Test
	public void theClassLoaderAndTheLoggingContextAreCarried() throws Exception {
		ClassLoader before = Thread.currentThread().getContextClassLoader();
		try (URLClassLoader loader = new URLClassLoader(new URL[0], before)) {
			Thread.currentThread().setContextClassLoader(loader);
			MDC.put("document", "d-17");
			Object[] seen = DeepStack.call("test", () -> {
				Object[] s = { Thread.currentThread().getContextClassLoader(), MDC.get("document") };
				MDC.put("document", "changed on the work's thread");
				return s;
			});
			assertSame(loader, seen[0]);
			assertEquals("d-17", seen[1]);
			assertEquals("the caller's is its own", "d-17", MDC.get("document"));
		} finally {
			Thread.currentThread().setContextClassLoader(before);
		}
		MDC.clear();
		assertNull(DeepStack.call("test", () -> MDC.get("document")));
	}

	/** What the work throws, the caller throws: the same object, checked, unchecked or an Error */
	@Test
	public void whatTheWorkThrowsTheCallerThrows() throws Exception {
		Throwable[] all = { new IOException("checked"), new IllegalStateException("unchecked"),
				new Docx4JException("docx4j's"), new StackOverflowError("an Error"), new AssertionError("another") };
		for (final Throwable t : all) {
			try {
				DeepStack.call("test", () -> {
					if (t instanceof Error) throw (Error) t;
					throw (Exception) t;
				});
				throw new IllegalStateException("nothing thrown for " + t);
			} catch (Throwable thrown) {
				assertSame(t, thrown);
			}
		}
	}

	/** An overflow on the work's thread is the caller's StackOverflowError, and the next work runs as usual */
	@Test
	public void anOverflowOnTheWorksThreadReachesTheCaller() throws Exception {
		try {
			DeepStack.call("test", () -> recurse(Integer.MAX_VALUE));
			throw new IllegalStateException("no overflow");
		} catch (StackOverflowError expected) {
			// as thrown
		}
		assertEquals(Integer.valueOf(100), DeepStack.call("test", () -> recurse(100)));
	}

	/** A caller interrupted while it waits has the work's result, and is interrupted still; the work was told */
	@Test
	public void anInterruptIsKept() throws Exception {
		final Thread caller = Thread.currentThread();
		Boolean workInterrupted = DeepStack.call("test", () -> {
			caller.interrupt(); // while the caller waits for this
			try {
				Thread.sleep(30_000);
				return Boolean.FALSE;
			} catch (InterruptedException e) {
				return Boolean.TRUE;
			}
		});
		assertTrue("the work's thread was interrupted", workInterrupted);
		assertTrue("the caller is interrupted when the work returns", Thread.interrupted());

		// interrupted before it started: the work is done all the same
		caller.interrupt();
		assertEquals("done", DeepStack.call("test", () -> "done"));
		assertTrue(Thread.interrupted());
		assertFalse(Thread.currentThread().isInterrupted());
	}

	// ------------------------------------------------------------------ the caller's thread first

	@Test
	public void theThresholdIsAHundredOrAsSet() {
		assertEquals(100, DeepStack.callerDepth());
		Docx4jProperties.setProperty(DeepStack.CALLER_DEPTH_PROPERTY, "40");
		assertEquals(40, DeepStack.callerDepth());
		Docx4jProperties.setProperty(DeepStack.CALLER_DEPTH_PROPERTY, "0");
		assertEquals(0, DeepStack.callerDepth());
		Docx4jProperties.setProperty(DeepStack.CALLER_DEPTH_PROPERTY, "deep");
		assertEquals("a value which is no number: the default", 100, DeepStack.callerDepth());
	}

	private static org.w3c.dom.Document nested(int elements) throws Exception {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < elements; i++) sb.append("<e").append(i % 3).append(">text");
		for (int i = elements - 1; i >= 0; i--) sb.append("<leaf/>after</e").append(i % 3).append(">");
		return org.docx4j.XmlUtils.getNewDocumentBuilder().parse(new org.xml.sax.InputSource(new java.io.StringReader(sb.toString())));
	}

	/** The nesting of a DOM is measured without recursion: the deepest here is the leaf in the innermost element */
	@Test
	public void aDomIsMeasured() throws Exception {
		org.w3c.dom.Document doc = nested(50); // 50 nested, and the leaf: 51 deep
		assertTrue(DeepStack.deeperThan(doc, 50));
		assertFalse(DeepStack.deeperThan(doc, 51));
		assertFalse(DeepStack.deeperThan(doc, 1000));
		assertTrue(DeepStack.deeperThan(doc, 1));
		// from an element: what is under it, itself the first level
		org.w3c.dom.Node tenth = doc.getDocumentElement();
		for (int i = 0; i < 10; i++) tenth = tenth.getFirstChild().getNextSibling();
		assertTrue(DeepStack.deeperThan(tenth, 40));
		assertFalse(DeepStack.deeperThan(tenth, 41));
		// a wide document is no deeper for its width; and one deep enough to matter is measured on this thread
		assertFalse(DeepStack.deeperThan(org.docx4j.XmlUtils.getNewDocumentBuilder().parse(new org.xml.sax.InputSource(
				new java.io.StringReader("<a><b/><b/><b><c/></b><b/>" + "<b/>".repeat(5000) + "</a>"))), 3));
		assertTrue(DeepStack.deeperThan(nested(400), 400));
	}

	/** Work on a part no deeper than the threshold runs once, on the caller's thread */
	@Test
	public void workOnAShallowPartStaysOnTheCallersThread() throws Exception {
		final org.w3c.dom.Document doc = nested(99); // 100 deep with its leaf
		final java.util.List<Thread> ran = new java.util.ArrayList<Thread>();
		String result = DeepStack.attempt("test", depth -> {
			ran.add(Thread.currentThread());
			assertTrue(depth.isCounted());
			assertFalse(depth.isSecondRun());
			depth.check(doc);
			return "done";
		});
		assertEquals("done", result);
		assertEquals(java.util.Collections.singletonList(Thread.currentThread()), ran);
	}

	/** Work on a part one level deeper is stopped where it asks, and run again from the start on the thread */
	@Test
	public void workOnADeeperPartMovesToTheThread() throws Exception {
		final org.w3c.dom.Document doc = nested(100); // 101 deep with its leaf
		final java.util.List<Thread> ran = new java.util.ArrayList<Thread>();
		final java.util.List<String> reached = new java.util.ArrayList<String>();
		String result = DeepStack.attempt("test", depth -> {
			ran.add(Thread.currentThread());
			reached.add(depth.isSecondRun() ? "second: before the check" : "first: before the check");
			depth.check(doc);
			reached.add(depth.isSecondRun() ? "second: after the check" : "first: after the check");
			assertFalse(depth.isCounted());
			return "done on " + Thread.currentThread().getName();
		});
		assertEquals(2, ran.size());
		assertSame(Thread.currentThread(), ran.get(0));
		assertNotSame(Thread.currentThread(), ran.get(1));
		assertEquals(java.util.Arrays.asList("first: before the check", "second: before the check", "second: after the check"), reached);
		assertEquals("done on " + Thread.currentThread().getName() + " (docx4j test)", result);
	}

	/** The same through a reader which counts, and a marshaller's listener which counts */
	@Test
	public void aReaderAndAMarshalAreCounted() throws Exception {
		StringBuilder xml = new StringBuilder();
		for (int i = 0; i < 101; i++) xml.append("<e>");
		for (int i = 0; i < 101; i++) xml.append("</e>");
		final byte[] bytes = xml.toString().getBytes("UTF-8");
		final java.util.List<Thread> ran = new java.util.ArrayList<Thread>();
		// The readers have docx4j's depth limit (512), as docx4j's own factories have it: under the JDK's own,
		// 100 from Java 25 (conf/jaxp.properties), the 101-deep document is refused before it is counted
		java.io.InputStream is = new java.io.ByteArrayInputStream(bytes);
		Integer elements = DeepStack.fromStream("test", is,
				stream -> XmlParserLimits.apply(javax.xml.stream.XMLInputFactory.newInstance()).createXMLStreamReader(stream),
				reader -> {
					ran.add(Thread.currentThread());
					int n = 0;
					while (reader.hasNext()) if (reader.next() == javax.xml.stream.XMLStreamConstants.START_ELEMENT) n++;
					return n;
				});
		assertEquals("read from the start again, and to the end", Integer.valueOf(101), elements);
		assertEquals(2, ran.size());
		assertNotSame(ran.get(0), ran.get(1));

		// 100 deep: read once, on this thread
		ran.clear();
		String shallow = xml.substring(3, xml.length() - 4);
		elements = DeepStack.fromStream("test", new java.io.ByteArrayInputStream(shallow.getBytes("UTF-8")),
				stream -> XmlParserLimits.apply(javax.xml.stream.XMLInputFactory.newInstance()).createXMLStreamReader(stream),
				reader -> {
					ran.add(Thread.currentThread());
					int n = 0;
					while (reader.hasNext()) if (reader.next() == javax.xml.stream.XMLStreamConstants.START_ELEMENT) n++;
					return n;
				});
		assertEquals(Integer.valueOf(100), elements);
		assertEquals(java.util.Collections.singletonList(Thread.currentThread()), ran);

		// a marshal: the listener is told of each object before and after it
		Thread[] second = new Thread[1];
		Integer most = DeepStack.attempt("test", depth -> {
			jakarta.xml.bind.Marshaller.Listener listener = depth.marshalListener();
			if (listener == null) {
				second[0] = Thread.currentThread();
				return -1;
			}
			for (int i = 0; i < 100; i++) listener.beforeMarshal("object");
			for (int i = 0; i < 100; i++) listener.afterMarshal("object");
			for (int i = 0; i < 100; i++) listener.beforeMarshal("object"); // a hundred again, after those were closed
			listener.beforeMarshal("the hundred and first inside them");
			return 0;
		});
		assertEquals("stopped at the 101st, and run again uncounted", Integer.valueOf(-1), most);
		assertNotSame(Thread.currentThread(), second[0]);
	}

	/** What the work throws, on either thread, is what the caller gets; the signal which moves it never is */
	@Test
	public void theWorksOwnFailureReachesTheCaller() throws Exception {
		final org.w3c.dom.Document deep = nested(200);
		final IllegalStateException onTheCallers = new IllegalStateException("on the caller's thread");
		try {
			DeepStack.attempt("test", depth -> { throw onTheCallers; });
			throw new AssertionError("nothing thrown");
		} catch (IllegalStateException e) {
			assertSame(onTheCallers, e);
		}
		final java.io.IOException onTheThread = new java.io.IOException("on the thread");
		try {
			DeepStack.attempt("test", depth -> {
				depth.check(deep);
				throw onTheThread;
			});
			throw new AssertionError("nothing thrown");
		} catch (java.io.IOException e) {
			assertSame(onTheThread, e);
		}
		// wrapped by the work on its way out, the signal still moves it
		assertEquals("moved", DeepStack.attempt("test", depth -> {
			try {
				depth.check(deep);
			} catch (RuntimeException e) {
				throw new Docx4JException("wrapped by the work", e);
			}
			return "moved";
		}));
	}

	/** With the stack at 0 all work stays on the caller's thread, uncounted; with the threshold at 0 all moves */
	@Test
	public void theTwoKeysAtZero() throws Exception {
		final org.w3c.dom.Document deep = nested(200);
		Docx4jProperties.setProperty(DeepStack.STACK_KB_PROPERTY, "0");
		assertSame(Thread.currentThread(), DeepStack.attempt("test", depth -> {
			assertFalse(depth.isCounted());
			depth.check(deep);
			return Thread.currentThread();
		}));
		Docx4jProperties.getProperties().remove(DeepStack.STACK_KB_PROPERTY);
		Docx4jProperties.setProperty(DeepStack.CALLER_DEPTH_PROPERTY, "0");
		final int[] runs = { 0 };
		assertNotSame(Thread.currentThread(), DeepStack.attempt("test", depth -> {
			runs[0]++;
			assertFalse(depth.isCounted());
			assertFalse("run once", depth.isSecondRun());
			return Thread.currentThread();
		}));
		assertEquals(1, runs[0]);
	}
}
