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
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import jakarta.xml.bind.annotation.XmlRootElement;

import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.junit.Test;
import org.plutext.jaxb.xslfo.LayoutMasterSet;
import org.plutext.jaxb.xslfo.ObjectFactory;
import org.plutext.jaxb.xslfo.SimplePageMaster;

/**
 * Issue 704: the walk a marshal makes (McDeclarations.plan) had taken an XSL-FO element's children
 * from whichever list getter reflection listed first, often one of its list-valued attributes, which
 * then marshalled as {@code keep-together=""} or the like (FOP logs an ERROR for some), the order
 * changing between JVM starts.
 */
public class XslFoTraversalTest {

	/** The issue's case. */
	@Test
	public void layoutMasterSetWalksItsPageMasters() throws Exception {
		ObjectFactory factory = new ObjectFactory();
		LayoutMasterSet lms = factory.createLayoutMasterSet();
		SimplePageMaster spm = factory.createSimplePageMaster();
		spm.setMasterName("default");
		lms.getSimplePageMasterOrPageSequenceMaster().add(spm);

		assertSame(lms.getSimplePageMasterOrPageSequenceMaster(), TraversalUtil.getChildrenImpl(lms));

		String xml = XmlUtils.marshaltoString(lms, Context.getXslFoContext());
		assertFalse(xml, xml.contains("=\"\""));
	}

	/** Every XSL-FO element, walked then marshalled, has no empty attribute. */
	@Test
	public void noElementGainsAnEmptyAttribute() throws Exception {
		ObjectFactory factory = new ObjectFactory();
		List<String> empty = new ArrayList<String>();
		int checked = 0;
		for (Method create : ObjectFactory.class.getDeclaredMethods()) {
			if (create.getParameterCount() != 0
					|| !create.getReturnType().isAnnotationPresent(XmlRootElement.class)) continue;
			Object element = create.invoke(factory);
			TraversalUtil.getChildrenImpl(element);
			String xml = XmlUtils.marshaltoString(element, Context.getXslFoContext());
			if (xml.contains("=\"\"")) empty.add(xml);
			checked++;
		}
		assertTrue("checked " + checked, checked > 50);
		assertTrue(empty.toString(), empty.isEmpty());
	}
}
