/*
 * Copyright 2026, Plutext Pty Ltd.
 *
 * This file is part of docx4j.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.docx4j.convert.out;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.docx4j.UnitsOfMeasurement;
import org.junit.After;
import org.junit.Test;

/**
 * {@link DeviceResolution} against Word's numbers on a 300 dpi printer (FX DocuPrint C2255) and a 600 dpi one
 * (Microsoft Print to PDF): the round dpiaudit, da05 (drawn sizes) and da01 (border ink), 2026-12-14.
 */
public class DeviceResolutionTest {

	@After
	public void reset() {
		System.clearProperty(DeviceResolution.PROPERTY);
	}

	@Test
	public void theDefaultIsTheReferencePrinters() {
		assertFalse(DeviceResolution.isSet());
		assertEquals(300, DeviceResolution.dpi());
		assertEquals(0.24, DeviceResolution.gridPt(), 1e-9);
	}

	@Test
	public void theProperty() {
		System.setProperty(DeviceResolution.PROPERTY, "600");
		assertTrue(DeviceResolution.isSet());
		assertEquals(600, DeviceResolution.dpi());
		assertEquals(0.12, DeviceResolution.gridPt(), 1e-9);
		// unusable values: the default, and not "set"
		for (String v : new String[] { "", "fine", "0", "-300", "12", "100000" }) {
			System.setProperty(DeviceResolution.PROPERTY, v);
			assertFalse(v, DeviceResolution.isSet());
			assertEquals(v, 300, DeviceResolution.dpi());
		}
	}

	/** Word draws text at its size to the nearest dot: { stated, at 300 dpi, at 600 dpi } (da05, three faces alike) */
	@Test
	public void drawnSizes() {
		double[][] word = {
			{ 7, 6.96, 6.96 }, { 8, 7.92, 8.04 }, { 9, 9.12, 9.00 }, { 10, 10.08, 9.96 }, { 10.5, 10.56, 10.56 },
			{ 11, 11.04, 11.04 }, { 11.5, 11.52, 11.52 }, { 12, 12.00, 12.00 }, { 14, 13.92, 14.04 }, { 16, 16.08, 15.96 },
		};
		for (double[] w : word) {
			assertEquals(w[0] + " at 300", w[1], DeviceResolution.nearestDot(w[0], 300), 1e-9);
			assertEquals(w[0] + " at 600", w[2], DeviceResolution.nearestDot(w[0], 600), 1e-9);
		}
	}

	/** Word inks a border in whole dots: { w:sz, at 300 dpi, at 600 dpi } (da01; w:sz 3 is Word's quarter-point line
	 *  on both printers, 0.24, which is not the grid's doing) */
	@Test
	public void borderInk() {
		double[][] word = {
			{ 2, 0.24, 0.24 }, { 4, 0.48, 0.48 }, { 6, 0.72, 0.72 }, { 8, 0.96, 0.96 }, { 12, 1.44, 1.44 },
			{ 18, 2.16, 2.16 }, { 24, 2.88, 3.00 },
		};
		for (double[] w : word) {
			assertEquals("sz " + w[0] + " at 300", w[1], UnitsOfMeasurement.eighthsToGridPt((int) w[0], 300), 1e-9);
			assertEquals("sz " + w[0] + " at 600", w[2], UnitsOfMeasurement.eighthsToGridPt((int) w[0], 600), 1e-9);
		}
		// the one-argument form follows the property
		assertEquals(2.88, UnitsOfMeasurement.eighthsToGridPt(24), 1e-9);
		System.setProperty(DeviceResolution.PROPERTY, "600");
		assertEquals(3.00, UnitsOfMeasurement.eighthsToGridPt(24), 1e-9);
	}
}
