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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.junit.Test;

/**
 * The test helper {@link BoundedRun} itself: it tells a value, an exception, an overflow and a time-out apart, and its
 * assertions fail on the last two.
 */
public class BoundedRunTest {

	private static int recurse(int n) {
		return n <= 0 ? 0 : 1 + recurse(n - 1);
	}

	@Test
	public void aValueIsReturned() {
		assertEquals(Integer.valueOf(1000), BoundedRun.completes("shallow", () -> recurse(1000), 10_000));
	}

	@Test
	public void anOverflowIsCaughtAndNamed() {
		BoundedRun.Outcome<Integer> o = BoundedRun.run("deep", () -> recurse(Integer.MAX_VALUE), 30_000);
		assertTrue(o.overflowed());
		assertFalse(o.timedOut());
		assertNull(o.value());
		assertTrue(o.describe(), o.describe().startsWith("deep: StackOverflowError"));
		try {
			BoundedRun.completes("deep", () -> recurse(Integer.MAX_VALUE), 30_000);
		} catch (AssertionError expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("StackOverflowError"));
			return;
		}
		fail("completes passed an overflow");
	}

	@Test
	public void anOverflowWrappedInAnExceptionStillCounts() {
		BoundedRun.Outcome<Integer> o = BoundedRun.run("wrapped", () -> {
			try {
				return recurse(Integer.MAX_VALUE);
			} catch (StackOverflowError e) {
				throw new Docx4JException("wrapped", e);
			}
		}, 30_000);
		assertTrue(o.thrown() instanceof Docx4JException);
		assertTrue(o.overflowed());
		try {
			BoundedRun.fails("wrapped", Docx4JException.class, () -> {
				try {
					return recurse(Integer.MAX_VALUE);
				} catch (StackOverflowError e) {
					throw new Docx4JException("wrapped", e);
				}
			}, 30_000);
		} catch (AssertionError expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("StackOverflowError"));
			return;
		}
		fail("fails accepted an overflow wrapped in the expected exception");
	}

	@Test
	public void theExpectedExceptionIsReturned() {
		IllegalStateException e = BoundedRun.fails("bound", IllegalStateException.class, () -> {
			throw new IllegalStateException("past the bound");
		}, 10_000);
		assertEquals("past the bound", e.getMessage());
	}

	@Test
	public void aTimeOutIsReported() {
		BoundedRun.Outcome<Object> o = BoundedRun.run("slow", () -> {
			Thread.sleep(60_000);
			return null;
		}, 200);
		assertTrue(o.timedOut());
		assertTrue(o.describe(), o.describe().contains("no answer in 200 ms"));
		assertTrue(o.describe(), o.describe().contains("sleep"));
	}

	private static int deepest;

	private static void descend(int n) {
		deepest = n;
		descend(n + 1);
	}

	@Test
	public void theStackIsOneMegabyte() {
		// A frame takes 16 bytes at the least (a return address and a saved frame pointer), so a 1 MB stack holds
		// fewer than 65,536; the fork's own stack, or the 8 MB of a main thread, would hold more than 100,000 of
		// these at C2's 48 bytes or so. A walk of 2,000 fits under either compiler.
		assertEquals(Integer.valueOf(2000), BoundedRun.completes("2,000", () -> recurse(2000), 10_000));
		deepest = 0;
		BoundedRun.Outcome<Object> o = BoundedRun.run("descend", () -> {
			descend(0);
			return null;
		}, 30_000);
		assertTrue(o.describe(), o.overflowed());
		assertTrue("reached " + deepest, deepest > 2000 && deepest < 100_000);
	}
}
