/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.model.images;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * An anchor's wrap distance is never negative, and a small negative written unsigned (4294967294, -2 EMU) is none:
 * it was read as 338,186pt, an obstacle reaching three pages, where Word ignores it.
 */
public class WrapDistanceTest {

	@Test
	public void anOrdinaryDistanceIsItsPoints() {
		assertEquals(9.0, WordXmlPictureE20.wrapDistance(114300L), 1e-9);
		assertEquals(0.0, WordXmlPictureE20.wrapDistance(0L), 1e-9);
		assertEquals(0.0, WordXmlPictureE20.wrapDistance(null), 1e-9);
	}

	@Test
	public void aNegativeWrittenUnsignedIsNone() {
		assertEquals(0.0, WordXmlPictureE20.wrapDistance(4294967294L), 1e-9); // -2
		assertEquals(0.0, WordXmlPictureE20.wrapDistance(2147483648L), 1e-9); // -2^31
		assertEquals(0.0, WordXmlPictureE20.wrapDistance(-12700L), 1e-9);
	}

	@Test
	public void theLargestPositiveSignedValueIsStillADistance() {
		assertEquals(Integer.MAX_VALUE / 12700d, WordXmlPictureE20.wrapDistance((long) Integer.MAX_VALUE), 1e-6);
	}
}
