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
package org.docx4j.org.apache.poi.hemf.record.emfplus;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/**
 * CR-089 phase 9, AN (round 6's 817b0ed8cc): an EMF+ pen's dash pattern is in multiples of the pen's width, as GDI+
 * reads it; POI's copy handed it to the stroke as lengths, some 200,000 dashes to a shape's edge, out of heap.
 */
public class HemfPlusPenDashTest {

	@Test
	public void thePatternIsInPenWidths() {
		// the document's pens: 9,534.5 world units wide (0.75 pt), a pattern of 8 and 4
		assertArrayEquals(new float[] {76276f, 38138f}, HemfPlusPen.dashesInPenWidths(new float[] {8, 4}, 9534.5), 0.5f);
		assertArrayEquals(new float[] {3f, 1f, 1f, 1f}, HemfPlusPen.dashesInPenWidths(new float[] {3, 1, 1, 1}, 1), 0f);
		// a dot: a dash of no length beside a space (round caps draw it)
		assertArrayEquals(new float[] {0f, 20f}, HemfPlusPen.dashesInPenWidths(new float[] {0, 2}, 10), 0f);
	}

	@Test
	public void aPenOfNoWidthIsOneUnitWide() {
		// as HwmfGraphics.getStroke draws it
		assertArrayEquals(new float[] {8f, 4f}, HemfPlusPen.dashesInPenWidths(new float[] {8, 4}, 0), 0f);
	}

	@Test
	public void aPatternShorterThanThePenIsWideIsSolid() {
		assertNull(HemfPlusPen.dashesInPenWidths(null, 10));
		assertNull(HemfPlusPen.dashesInPenWidths(new float[0], 10));
		assertNull(HemfPlusPen.dashesInPenWidths(new float[] {0, 0}, 10));
		assertNull(HemfPlusPen.dashesInPenWidths(new float[] {0.25f, 0.25f}, 10));
		assertNull(HemfPlusPen.dashesInPenWidths(new float[] {-1, -1}, 10));
		assertNull(HemfPlusPen.dashesInPenWidths(new float[] {Float.NaN, Float.NaN}, 10));
	}
}
