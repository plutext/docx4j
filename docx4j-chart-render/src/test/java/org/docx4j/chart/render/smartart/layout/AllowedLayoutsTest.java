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
package org.docx4j.chart.render.smartart.layout;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.docx4j.XmlUtils;
import org.docx4j.dml.diagram.CTDataModel;
import org.junit.Test;

/** The allow-list's two tiers and what counts as a hand edit (CR-082 phase 8 findings §9). */
public class AllowedLayoutsTest {

	private static final String PROCESS1 = "urn:microsoft.com/office/officeart/2005/8/layout/process1";
	private static final String DEFAULT = "urn:microsoft.com/office/officeart/2005/8/layout/default";

	private static final String[] CUST = { "custAng=\"60000\"", "custFlipVert=\"1\"", "custFlipHor=\"1\"", "custSzX=\"914400\"",
			"custSzY=\"914400\"", "custScaleX=\"120000\"", "custScaleY=\"80000\"", "custT=\"1\"", "custLinFactX=\"10000\"",
			"custLinFactY=\"10000\"", "custLinFactNeighborX=\"10000\"", "custLinFactNeighborY=\"10000\"", "custRadScaleRad=\"110000\"",
			"custRadScaleInc=\"10000\"" };

	/** A data model of a document point and one node, the node's prSet carrying {@code attrs} */
	private static CTDataModel data(String attrs) throws Exception {
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString(
				"<dgm:dataModel xmlns:dgm=\"http://schemas.openxmlformats.org/drawingml/2006/diagram\""
						+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"><dgm:ptLst>"
						+ "<dgm:pt modelId=\"{00000000-0000-0000-0000-000000000000}\" type=\"doc\"><dgm:prSet phldr=\"1\"/></dgm:pt>"
						+ "<dgm:pt modelId=\"{00000000-0000-0000-0000-000000000001}\"><dgm:prSet phldrT=\"[Text]\" " + attrs + "/>"
						+ "<dgm:t><a:bodyPr/><a:p><a:r><a:t>One</a:t></a:r></a:p></dgm:t></dgm:pt>"
						+ "</dgm:ptLst><dgm:cxnLst/></dgm:dataModel>"));
	}

	@Test
	public void everyCustAttributeOfAPointsPrSetIsAHandEdit() throws Exception {
		assertNull(AllowedLayouts.handEdit(data("")));
		assertNull(AllowedLayouts.handEdit(null));
		for (String a : CUST) {
			assertEquals(a, a.substring(0, a.indexOf('=')), AllowedLayouts.handEdit(data(a)));
		}
	}

	@Test
	public void theSecondTierIsLaidOutOnlyWithNoHandEdit() throws Exception {
		assertFalse(AllowedLayouts.allows(PROCESS1));
		assertTrue(AllowedLayouts.onlyUnedited(PROCESS1));
		assertTrue(AllowedLayouts.onlyUnedited(PROCESS1 + "#2"));
		assertTrue(AllowedLayouts.allows(PROCESS1, data("")));
		assertFalse(AllowedLayouts.allows(PROCESS1, data("custT=\"1\"")));
		// the first tier, edited or not
		assertTrue(AllowedLayouts.allows(DEFAULT));
		assertFalse(AllowedLayouts.onlyUnedited(DEFAULT));
		assertTrue(AllowedLayouts.allows(DEFAULT, data("custT=\"1\"")));
		assertFalse(AllowedLayouts.allows("urn:example.com/not/listed", data("")));
	}
}
