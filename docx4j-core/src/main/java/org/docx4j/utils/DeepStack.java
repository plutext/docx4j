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

import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.util.StreamReaderDelegate;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.w3c.dom.Node;

import jakarta.xml.bind.Marshaller;

/**
 * Runs work whose recursion follows the nesting of a part's XML so that it finishes however deep the part is
 * nested, up to the deepest docx4j's parsers accept ({@link XmlParserLimits}): on the caller's thread while the
 * part is no deeper than a threshold, and for a part which is, on a thread of its own with a stack sized for the
 * parsers' limit.
 *
 * <p>It is for the stylesheets a part goes through whole: the preprocessing stylesheet (mc-preprocessor.xslt), which
 * every part of a Strict package goes through, and a part of any package whose first unmarshal met content it didn't
 * expect; and the one which removes content controls after a bind.  An XSLT processor recurses once per level of the
 * tree, in frames several times the size of those of docx4j's own walks, and nothing in Java bounds it.  Measured at
 * 17.3.8 (Java 21, tables nested in tables, on a 1 MB stack): with the C1 compiler alone the preprocessing transform
 * ran out of stack from depth 303 (3.4 KB a level), the removal stylesheet from 480 and the marshal before it from
 * 468 (2.2 KB a level); with both compilers in a cold JVM the preprocessing transform from 384.  The parsers' limit
 * is 512.</p>
 *
 * <p><b>The threshold.</b> Work on a part nested no deeper than {@value #DEFAULT_CALLER_DEPTH} elements runs on the
 * caller's thread, as it always did: at 3.4 KB a level that is a third of the JVM's default 1 MB stack, which
 * leaves the rest to the caller's own frames, and it is more than twice the deepest part of the 1,118 documents of
 * the layout corpora (39).  {@value #CALLER_DEPTH_PROPERTY} in docx4j.properties sets it (a JVM run with a smaller
 * {@code -Xss} wants it lower, in proportion); 0 sends every part to the thread.  The depth is found as the work
 * goes ({@link Depth}): a DOM is measured before it is transformed; a stream is counted as it is read, and a
 * marshal as it is written, and the work stopped when the count passes the threshold, before its recursion is any
 * deeper than that, and started again on the thread.  So a part of ordinary depth costs a count, and no thread;
 * a deep one is partly done twice.</p>
 *
 * <p><b>The stack.</b> {@value #BYTES_PER_LEVEL} bytes a level (the most measured) for twice the parsers' depth limit,
 * and not less than 4 MB: 4 MB at the default limit of 512.  It is address space reserved for the thread, of which
 * the pages the work reaches are used, and given back when the work is done.  {@value #STACK_KB_PROPERTY} in
 * docx4j.properties sets it, in KB; 0 there runs all the work on the caller's thread, as before 17.3.8.</p>
 *
 * <p><b>The thread.</b> A new daemon thread for each piece of work, which the caller waits for: no pool, so nothing
 * is kept between calls, and no thread is used again after running out of stack.  It has the caller's context class
 * loader and logging context (the SLF4J MDC).  What the work throws, the caller throws: the same exception or Error
 * object.  A caller interrupted while it waits goes on waiting (the work is not abandoned half-done), and is
 * interrupted when the work returns; the work's thread is interrupted too, should it be waiting on anything.  Other
 * thread-local state isn't carried: work given to this must not depend on any.  Work started from such a thread
 * runs on it, with no second thread.</p>
 *
 * <p>Where the JVM can't start a thread (its limit of threads or of memory reached, or a security policy), the work
 * runs on the caller's thread, with a warning logged once.</p>
 *
 * @since 17.3.8
 */
public final class DeepStack {

	private static final Logger log = LoggerFactory.getLogger(DeepStack.class);

	/** The docx4j.properties key: the stack of the thread, in KB; 0 for the caller's own thread */
	public static final String STACK_KB_PROPERTY = "docx4j.jaxb.preprocess.stackKB";

	/** The docx4j.properties key: the deepest nesting, in elements, worked on the caller's thread; 0 for none */
	public static final String CALLER_DEPTH_PROPERTY = "docx4j.jaxb.preprocess.callerDepth";

	/** The deepest nesting worked on the caller's thread, where {@value #CALLER_DEPTH_PROPERTY} doesn't say */
	public static final int DEFAULT_CALLER_DEPTH = 100;

	/** The stack one level of nesting is allowed: the most the preprocessing transform was measured to use */
	public static final int BYTES_PER_LEVEL = 3500;

	static final long MIN_STACK_BYTES = 4L << 20;
	static final long MAX_STACK_BYTES = 256L << 20;

	private static final String JDK_MAX_ELEMENT_DEPTH = "jdk.xml.maxElementDepth";

	private static final AtomicBoolean WARNED = new AtomicBoolean(false);

	private DeepStack() {}

	/**
	 * The stack the thread gets, in bytes; 0 where the work is to run on the caller's thread.
	 * {@value #STACK_KB_PROPERTY} where set; else {@value #BYTES_PER_LEVEL} bytes for each of twice the levels the
	 * parsers accept ({@link XmlParserLimits#maxElementDepth()}, or the JVM's own limit where that stands), between
	 * 4 MB and 256 MB; 4 MB where the parsers have no limit.
	 */
	public static long stackBytes() {
		String own = Docx4jProperties.getProperty(STACK_KB_PROPERTY);
		if (own != null && !own.trim().isEmpty()) {
			try {
				long kb = Long.parseLong(own.trim());
				if (kb >= 0) return kb * 1024;
			} catch (NumberFormatException e) {
				// as below
			}
			log.warn(STACK_KB_PROPERTY + "=" + own + " is not a whole number of 0 or more; using the default");
		}
		Integer depth = XmlParserLimits.maxElementDepth();
		if (depth == null) {
			try {
				depth = Integer.getInteger(JDK_MAX_ELEMENT_DEPTH);
			} catch (SecurityException e) {
				depth = null;
			}
		}
		if (depth == null || depth <= 0) return MIN_STACK_BYTES;
		return Math.max(MIN_STACK_BYTES, Math.min(MAX_STACK_BYTES, 2L * depth * BYTES_PER_LEVEL));
	}

	/**
	 * The deepest nesting, in elements, worked on the caller's thread: {@value #CALLER_DEPTH_PROPERTY} where set
	 * (0: none, every part goes to the thread), else {@value #DEFAULT_CALLER_DEPTH}.
	 */
	public static int callerDepth() {
		String own = Docx4jProperties.getProperty(CALLER_DEPTH_PROPERTY);
		if (own != null && !own.trim().isEmpty()) {
			try {
				int n = Integer.parseInt(own.trim());
				if (n >= 0) return n;
			} catch (NumberFormatException e) {
				// as below
			}
			log.warn(CALLER_DEPTH_PROPERTY + "=" + own + " is not a whole number of 0 or more; using "
					+ DEFAULT_CALLER_DEPTH);
		}
		return DEFAULT_CALLER_DEPTH;
	}

	/** The thread the work runs on */
	private static final class Worker<T> extends Thread {

		private final Callable<T> task;
		private final Map<String, String> mdc;
		private T value;
		private Throwable thrown;

		Worker(String name, long stackBytes, Callable<T> task, Map<String, String> mdc) {
			super(null, null, name, stackBytes);
			this.task = task;
			this.mdc = mdc;
		}

		@Override
		public void run() {
			try {
				if (mdc != null) MDC.setContextMap(mdc);
				value = task.call();
			} catch (Throwable t) {
				thrown = t;
			}
		}
	}

	/**
	 * Runs the task on a thread with {@link #stackBytes()} of stack, and returns what it returns or throws what it
	 * throws; on the caller's thread where that is 0, where the caller is such a thread already, or where no thread
	 * can be started.
	 *
	 * @param what a word or two for the thread's name, which a log line or a thread dump shows: "mc-preprocessor"
	 */
	public static <T> T call(String what, Callable<T> task) throws Exception {
		Thread caller = Thread.currentThread();
		if (caller instanceof Worker) return task.call();
		long stackBytes = stackBytes();
		if (stackBytes <= 0) return task.call();

		Worker<T> worker;
		try {
			worker = new Worker<T>(caller.getName() + " (docx4j " + what + ")", stackBytes, task,
					MDC.getCopyOfContextMap());
			worker.setDaemon(true);
			worker.setContextClassLoader(caller.getContextClassLoader());
			worker.start();
		} catch (OutOfMemoryError | RuntimeException e) {
			// "unable to create native thread", or a policy which forbids it: nothing has run yet
			if (!WARNED.getAndSet(true)) {
				log.warn("Could not start a thread with a " + (stackBytes >> 10) + " KB stack for " + what
						+ "; it runs on the caller's thread, where content nested deeply may be more than the stack "
						+ "holds: " + e);
			}
			return task.call();
		}

		boolean interrupted = false;
		for (;;) {
			try {
				worker.join(); // a happens-before edge: the worker's writes are visible after it
				break;
			} catch (InterruptedException e) {
				interrupted = true;
				worker.interrupt();
			}
		}
		if (interrupted) caller.interrupt();

		Throwable thrown = worker.thrown;
		if (thrown instanceof Exception) throw (Exception) thrown;
		if (thrown instanceof Error) throw (Error) thrown;
		if (thrown != null) throw new IllegalStateException(thrown); // a Throwable which is neither: not thrown by Java code
		return worker.value;
	}

	// ------------------------------------------------------------------ the caller's thread first

	/**
	 * What stops work on the caller's thread when the part proves deeper than the threshold: thrown by
	 * {@link Depth}'s counts, and caught by {@link #attempt}, which starts the work again on the thread.  It never
	 * reaches a caller of this class.  It carries no stack trace: it is thrown in the ordinary course of a deep
	 * part, not for anything amiss.
	 */
	@SuppressWarnings("serial")
	private static final class Deeper extends RuntimeException {
		Deeper() {
			super("nested deeper than the caller's thread is used for", null, false, false);
		}
	}

	private static boolean isDeeper(Throwable t) {
		int guard = 0;
		for (Throwable x = t; x != null && guard < 64; x = x.getCause(), guard++) {
			if (x instanceof Deeper) return true;
			if (x.getCause() == x) break;
		}
		return false;
	}

	/**
	 * What a piece of work asks, as it goes, whether its part is nested deeper than the caller's thread is used
	 * for.  On the caller's thread each of its counts stops the work (by an exception of this class's own) when
	 * the depth passes the threshold; on the thread sized for depth they count nothing.
	 */
	public static final class Depth {

		private final int limit; // 0 or less: not counting
		private final boolean again;

		private Depth(int limit, boolean again) {
			this.limit = limit;
			this.again = again;
		}

		/** Whether this run is on the caller's thread, and stops at the threshold */
		public boolean isCounted() {
			return limit > 0;
		}

		/**
		 * Whether the work was started on the caller's thread and stopped, and this is its second run: its input
		 * is to be read from the start again, and whatever the first run made is to be made afresh.
		 */
		public boolean isSecondRun() {
			return again;
		}

		/**
		 * A reader to give the work in place of this one: it counts the elements open as they are read, and stops
		 * the work when they are more than the threshold.  The reader itself, where this run isn't counted.
		 */
		public XMLStreamReader counted(XMLStreamReader reader) {
			if (limit <= 0) return reader;
			final int max = limit;
			return new StreamReaderDelegate(reader) {
				private int open = 0;

				private int seen(int event) {
					if (event == START_ELEMENT) {
						if (++open > max) throw new Deeper();
					} else if (event == END_ELEMENT) {
						open--;
					}
					return event;
				}

				@Override
				public int next() throws XMLStreamException {
					return seen(super.next());
				}

				@Override
				public int nextTag() throws XMLStreamException {
					return seen(super.nextTag());
				}
			};
		}

		/**
		 * Stops the work where this node (a document, or an element and what is under it) is nested deeper than
		 * the threshold.  The nesting is measured without recursion, and no further than it takes to know.
		 */
		public void check(Node root) {
			if (limit > 0 && root != null && deeperThan(root, limit)) throw new Deeper();
		}

		/**
		 * A listener to give a marshaller: it counts the objects being marshalled one inside another (which is
		 * the nesting of their elements, near enough), and stops the work when they are more than the threshold.
		 * Null where this run isn't counted.
		 */
		public Marshaller.Listener marshalListener() {
			if (limit <= 0) return null;
			final int max = limit;
			return new Marshaller.Listener() {
				private int open = 0;

				@Override
				public void beforeMarshal(Object source) {
					if (++open > max) throw new Deeper();
				}

				@Override
				public void afterMarshal(Object source) {
					open--;
				}
			};
		}
	}

	/** Whether elements under root (root included, where it is one) nest deeper than limit: an iterative walk */
	static boolean deeperThan(Node root, int limit) {
		int open = 0;
		Node n = root;
		while (n != null) {
			if (n.getNodeType() == Node.ELEMENT_NODE && ++open > limit) return true;
			Node child = n.getFirstChild();
			if (child != null) {
				n = child;
				continue;
			}
			// no children: leave this node, and each ancestor which has no sibling after it
			for (;;) {
				if (n.getNodeType() == Node.ELEMENT_NODE) open--;
				if (n == root) return false;
				Node sibling = n.getNextSibling();
				if (sibling != null) {
					n = sibling;
					break;
				}
				n = n.getParentNode();
				if (n == null) return false;
			}
		}
		return false;
	}

	/** Work which can be run twice: see {@link #attempt} */
	public interface Attempt<T> {
		T run(Depth depth) throws Exception;
	}

	/**
	 * Runs the work on the caller's thread, with a {@link Depth} whose counts stop it if the part proves nested
	 * deeper than {@link #callerDepth()}; and where one does, runs it again from the start on a thread with
	 * {@link #stackBytes()} of stack ({@link #call}), with a Depth which counts nothing and says it is the second
	 * run.  The work must be able to start again: read its input from the start, and make its result afresh.
	 * It must ask the Depth before it recurses (measure its DOM, read through the counted reader, marshal with
	 * the listener): work which doesn't ask stays on the caller's thread however deep its part is.
	 *
	 * <p>With {@value #STACK_KB_PROPERTY} at 0 the work runs once on the caller's thread, uncounted; with
	 * {@value #CALLER_DEPTH_PROPERTY} at 0, once on the thread; and likewise once, uncounted, when the caller is
	 * such a thread already.</p>
	 *
	 * @param what a word or two for the thread's name
	 * @return what the work returned, on whichever thread finished it
	 */
	public static <T> T attempt(final String what, final Attempt<T> attempt) throws Exception {
		if (Thread.currentThread() instanceof Worker || stackBytes() <= 0) {
			return attempt.run(new Depth(0, false));
		}
		final int limit = callerDepth();
		if (limit > 0) {
			try {
				return attempt.run(new Depth(limit, false));
			} catch (Exception e) {
				if (!isDeeper(e)) throw e;
				// deeper than the threshold, and stopped before its recursion was: again, on the thread
			}
		}
		return call(what, new Callable<T>() {
			@Override
			public T call() throws Exception {
				return attempt.run(new Depth(0, limit > 0));
			}
		});
	}

	// ------------------------------------------------------------------ a transform

	/** Opens a reader on a stream, as the caller configures its readers */
	public interface Readers {
		XMLStreamReader open(InputStream is) throws Exception;
	}

	/** What is done with the reader: a transform from it, into a result made here */
	public interface StreamWork<T> {
		T from(XMLStreamReader reader) throws Exception;
	}

	/**
	 * Work which reads a stream through an XMLStreamReader and recurses with its nesting (a transform from a
	 * StAXSource), by {@link #attempt}: on the caller's thread, counting the depth as it reads; and where the part
	 * proves deep, the stream is rewound to where it was and the work run again on the thread.  A stream which
	 * can't be rewound (no mark and reset) is worked on the thread at once.
	 *
	 * @param work makes its result afresh each time it is called
	 */
	public static <T> T fromStream(String what, final InputStream is, final Readers readers, final StreamWork<T> work)
			throws Exception {
		if (!is.markSupported()) {
			return call(what, new Callable<T>() {
				@Override
				public T call() throws Exception {
					return work.from(readers.open(is));
				}
			});
		}
		is.mark(Integer.MAX_VALUE);
		return attempt(what, new Attempt<T>() {
			@Override
			public T run(Depth depth) throws Exception {
				if (depth.isSecondRun()) is.reset();
				return work.from(depth.counted(readers.open(is)));
			}
		});
	}

	/**
	 * {@code XmlUtils.transform(source, template, transformParameters, result)} for a stylesheet which recurses
	 * once per level of the source's nesting: a DOM source is measured, and transformed on the caller's thread if
	 * it is no deeper than the threshold, else on the thread ({@link #attempt}); a source of another kind, whose
	 * depth can't be known without reading it, on the thread ({@link #call}; for a stream, {@link #fromStream}
	 * reads it on the caller's thread first).
	 */
	public static void transform(final javax.xml.transform.Source source, final javax.xml.transform.Templates template,
			final Map<String, Object> transformParameters, final javax.xml.transform.Result result)
			throws Docx4JException {
		if (source instanceof javax.xml.transform.dom.DOMSource) {
			final Node node = ((javax.xml.transform.dom.DOMSource) source).getNode();
			run(new Attempt<Void>() {
				@Override
				public Void run(Depth depth) throws Exception {
					depth.check(node); // before anything is written to the result
					XmlUtils.transform(source, template, transformParameters, result);
					return null;
				}
			});
			return;
		}
		try {
			call("transform", new Callable<Void>() {
				@Override
				public Void call() throws Exception {
					XmlUtils.transform(source, template, transformParameters, result);
					return null;
				}
			});
		} catch (Docx4JException | RuntimeException e) {
			throw e;
		} catch (Exception e) {
			throw new Docx4JException(e.getMessage(), e); // XmlUtils.transform declares no other
		}
	}

	/** As {@link #transform(javax.xml.transform.Source, javax.xml.transform.Templates, Map, javax.xml.transform.Result)}, from a DOM document */
	public static void transform(final org.w3c.dom.Document doc, final javax.xml.transform.Templates template,
			final Map<String, Object> transformParameters, final javax.xml.transform.Result result)
			throws Docx4JException {
		run(new Attempt<Void>() {
			@Override
			public Void run(Depth depth) throws Exception {
				depth.check(doc); // before anything is written to the result
				XmlUtils.transform(doc, template, transformParameters, result);
				return null;
			}
		});
	}

	private static void run(Attempt<Void> transform) throws Docx4JException {
		try {
			attempt("transform", transform);
		} catch (Docx4JException | RuntimeException e) {
			throw e;
		} catch (Exception e) {
			throw new Docx4JException(e.getMessage(), e); // XmlUtils.transform declares no other
		}
	}
}
