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
package org.docx4j.model.properties.run;

import org.docx4j.dml.CTTextCharacterProperties;
import org.docx4j.model.shapes.WordArtText;
import org.docx4j.wml.RPr;
import org.w3c.dom.Element;

/**
 * A run's 3-D ({@code w14:props3d}, with its {@code w14:scene3d}), which CSS can't draw (CR-083 phase 6, D27): in HTML
 * the run stays text in its fill's colour, its other effects as {@link TextShadow} and {@link TextOutline} write them,
 * and its 3-D is reported ({@link WordArtText#BODY_EFFECT}). Word's "no 3-D" ({@link WordArtText#drawsNothing(
 * org.docx4j.w14.CTProps3D)}) isn't. The PDF output draws it through the FO renderer fork's text effects, not an FO
 * property.
 *
 * @since 17.3.7
 */
public class TextThreeD extends AbstractRunProperty {

	/** Not a CSS property: nothing is written */
	public final static String CSS_NAME = "docx4j-3d";

	/** @param rPr the run's properties: its props3d and scene3d */
	public TextThreeD(RPr rPr) {
		this.setObject(rPr);
	}

	@Override
	public String getCssName() {
		return CSS_NAME;
	}

	@Override
	public String getCssProperty() {
		RPr rPr = (RPr) this.getObject();
		// as the PDF draws it: a bevel or depth, or a rig lighting the face alone (CR-083 phase 6 findings section 8.1)
		if ((rPr.getProps3D() != null && !WordArtText.drawsNothing(rPr.getProps3D()))
				|| WordArtText.lightsAlone(rPr.getScene3D(), rPr.getProps3D())) {
			TextEffectCss.report("3-D on body text, drawn flat");
		}
		return CSS_NULL;
	}

	@Override
	public void setXslFO(Element foElement) {
		// drawn by the FO renderer fork's text effects (CR-083 phases 5 and 6), not by an FO property
	}

	@Override
	public void set(RPr rPr) {
		RPr from = (RPr) this.getObject();
		rPr.setScene3D(from.getScene3D());
		rPr.setProps3D(from.getProps3D());
	}

	@Override
	public void set(CTTextCharacterProperties rPr) {
		// TODO
	}
}
