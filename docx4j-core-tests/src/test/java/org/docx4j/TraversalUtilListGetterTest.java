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
package org.docx4j;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import javax.xml.namespace.QName;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.dml.chart.CTBarChart;
import org.docx4j.dml.chart.CTBarSer;
import org.docx4j.dml.diagram.CTForEach;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.SpreadsheetMLPackage;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.SpreadsheetML.WorksheetPart;
import org.junit.Test;
import org.xlsx4j.sml.CTSelection;

/**
 * The reflective fallback of {@link TraversalUtil#getChildrenImpl(Object)}: it takes a class's
 * children from a list of child elements, never from a list-valued attribute, and the same one on
 * every JVM start (issue 704). The issue's own case, XSL-FO's layout-master-set, is tested in
 * docx4j-export-fo-tests (XslFoTraversalTest).
 */
public class TraversalUtilListGetterTest {

	/** A class whose only list is an attribute has no children; asking for them had created sqref="". */
	@Test
	public void attributeListIsNotChildren() throws Exception {
		CTSelection selection = new CTSelection();
		selection.setActiveCell("A1");

		assertNull(TraversalUtil.getChildrenImpl(selection));

		String xml = XmlUtils.marshaltoString(new JAXBElement<CTSelection>(
				new QName("http://schemas.openxmlformats.org/spreadsheetml/2006/main", "selection"),
				CTSelection.class, selection), true, org.xlsx4j.jaxb.Context.jcSML);
		assertFalse(xml, xml.contains("sqref"));
	}

	/** SmartArt's dgm:forEach: its children, not one of its six attribute lists (axis, ptType, cnt ..). */
	@Test
	public void forEachWalksItsChildren() throws Exception {
		CTForEach forEach = new CTForEach();
		forEach.setName("Name0");

		assertSame(forEach.getAlgOrShapeOrPresOf(), TraversalUtil.getChildrenImpl(forEach));

		String xml = XmlUtils.marshaltoString(new JAXBElement<CTForEach>(
				new QName("http://schemas.openxmlformats.org/drawingml/2006/diagram", "forEach"),
				CTForEach.class, forEach), true, Context.jc);
		assertFalse(xml, xml.contains("=\"\""));
	}

	/**
	 * A worksheet's walk is its first list in schema order (cols), not its mc:AlternateContent, nor
	 * is its controls element's; the save still finds their Choices and declares a prefix only the
	 * source bound, on each Choice (CR-052).
	 */
	@Test
	public void worksheetChoicesAreStillFound() throws Exception {
		String xml = "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\""
				+ " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
				+ " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\">"
				+ "<sheetData/>"
				+ "<controls>"
				+ "<mc:AlternateContent>"
				+ "<mc:Choice xmlns:bar=\"urn:bar\" Requires=\"bar\"><control shapeId=\"1025\" r:id=\"rId1\"/></mc:Choice>"
				+ "</mc:AlternateContent>"
				+ "</controls>"
				+ "<mc:AlternateContent>"
				+ "<mc:Choice xmlns:foo=\"urn:foo\" Requires=\"foo\"><picture r:id=\"rId2\"/></mc:Choice>"
				+ "</mc:AlternateContent>"
				+ "</worksheet>";
		SpreadsheetMLPackage pkg = SpreadsheetMLPackage.createPackage();
		WorksheetPart part = pkg.createWorksheetPart(new PartName("/xl/worksheets/sheet1.xml"), "Sheet1", 1);
		part.unmarshal(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
		org.xlsx4j.sml.Worksheet ws = part.getContents();
		assertSame(ws.getCols(), TraversalUtil.getChildrenImpl(ws));
		assertSame(ws.getControls().getControl(), TraversalUtil.getChildrenImpl(ws.getControls()));

		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		part.marshal(bos);
		String out = new String(bos.toByteArray(), StandardCharsets.UTF_8);
		assertTrue(out, out.contains("<mc:Choice xmlns:foo=\"urn:foo\" Requires=\"foo\">"));
		assertTrue(out, out.contains("<mc:Choice xmlns:bar=\"urn:bar\" Requires=\"bar\">"));
	}

	/** Of several lists of child elements, the first in the schema's order (c:ser before c:serLines, c:axId). */
	@Test
	public void firstChildListInSchemaOrder() {
		CTBarChart barChart = new CTBarChart();
		barChart.getSer().add(new CTBarSer());

		assertSame(barChart.getSer(), TraversalUtil.getChildrenImpl(barChart));
	}
}
