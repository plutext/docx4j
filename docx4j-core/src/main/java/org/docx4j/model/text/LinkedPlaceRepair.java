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
package org.docx4j.model.text;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import org.docx4j.TraversalUtil;
import org.docx4j.TraversalUtil.CallbackImpl;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.jaxb.McMode;
import org.docx4j.model.datastorage.LinkedPlace;
import org.docx4j.openpackaging.io3.RepairMode;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.CTSdtCell;
import org.docx4j.wml.CTSdtContentCell;
import org.docx4j.wml.CTSdtRow;
import org.docx4j.wml.ContentAccessor;
import org.docx4j.wml.ObjectFactory;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.SdtElement;
import org.docx4j.wml.SdtPr;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Word's repair of a control linked to one value and round more than one value's place ({@link LinkedPlace}), made before
 * binding where the package was loaded with {@code repair: word}: the control is left round one paragraph or one cell, the
 * rest of what it held is taken out, and binding then writes the value there (Word 365, docx4j-python's rounds cr049-w0,
 * cr049-w2 and cr014-nc). In the other modes nothing is repaired, since this deletes text.
 *
 * <p>A row's control is put round the one cell left, where Word leaves it round the row: Word repairs that again when it
 * next opens the file.
 *
 * <p>For docx4j's own use.
 *
 * @since 17.3.10
 */
public final class LinkedPlaceRepair {

	private static final Logger log = LoggerFactory.getLogger(LinkedPlaceRepair.class);

	private final WordprocessingMLPackage pkg;
	private final BoundValues values;
	/** Controls looked at, and left as they are. */
	private final Set<Object> kept = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());

	private LinkedPlaceRepair(WordprocessingMLPackage pkg) {
		this.pkg = pkg;
		this.values = new BoundValues(pkg);
	}

	/** Whether the package is one to be read, and bound, as Word's repair leaves it: not {@code all}, since this repair deletes text. */
	public static boolean isAskedFor(org.docx4j.openpackaging.packages.OpcPackage pkg) {
		RepairMode mode = pkg.getRepairMode() != null ? pkg.getRepairMode() : RepairMode.fromProperty();
		return mode == RepairMode.WORD;
	}

	/** Repairs the controls in a part's content (a document, header or footer). */
	public static void apply(WordprocessingMLPackage pkg, Object content) {
		LinkedPlaceRepair repair = new LinkedPlaceRepair(pkg);
		for (SdtElement sdt = repair.next(content); sdt != null; sdt = repair.next(content)) repair.repair(sdt);
	}

	/** The first control, the outer before the inner, still to be looked at. */
	private SdtElement next(Object content) {
		final SdtElement[] found = new SdtElement[1];
		new TraversalUtil(content, new CallbackImpl() {
			@Override
			public List<Object> apply(Object o) {
				if (found[0] == null && o instanceof SdtElement && !kept.contains(o) && LinkedPlace.holdsMoreThanOneValue((SdtElement) o)) found[0] = (SdtElement) o;
				return null;
			}

			@Override
			public boolean shouldTraverse(Object o) {
				return found[0] == null;
			}
		}, McMode.ALL);
		return found[0];
	}

	private void repair(SdtElement sdt) {
		kept.add(sdt); // once is enough, whatever comes of it
		SdtPr pr = sdt.getSdtPr();
		String value = BoundValues.showsText(pr) ? values.value(pr.getDataBinding()) : null;
		if (value != null) value = BoundValues.shown(pr, value, pkg, null);
		if (value == null || values.hasElements(pr.getDataBinding(), pr.getDataBinding().getXpath())) return;
		boolean placeholder = Extractor.showingPlaceholder(pr);
		if (value.equals(placeholder ? "" : storedText(sdt))) return; // Word keeps the content

		List<Object> content = sdt.getSdtContent().getContent();
		if (LinkedPlace.holdsOnlyAControl(sdt)) {
			replace(sdt, new java.util.ArrayList<Object>(content)); // the inner control is what is left
			return;
		}
		plainText(pr);
		Tbl tbl = first(content, Tbl.class);
		P beside = first(content, P.class);
		if (tbl != null && beside != null) {
			// Word keeps the last of the two (round cr049-d)
			for (Object o : content) {
				Object v = XmlUtils.unwrap(o);
				if (v instanceof Tbl) {
					tbl = (Tbl) v;
					beside = null;
				} else if (v instanceof P) {
					beside = (P) v;
				}
			}
		}
		if (sdt instanceof CTSdtRow) {
			Tr tr = first(content, Tr.class);
			if (tr == null) return;
			CTSdtCell cell = new ObjectFactory().createCTSdtCell();
			cell.setSdtPr(pr);
			cell.setSdtContent(new CTSdtContentCell());
			cell.getSdtContent().getContent().add(new ObjectFactory().createCTSdtContentCellTc(emptied(first(tr.getContent(), Tc.class))));
			tr.getContent().clear();
			tr.getContent().add(new ObjectFactory().createTrSdt(cell));
			replace(sdt, Collections.<Object>singletonList(tr));
		} else if (sdt instanceof CTSdtCell) {
			Tc tc = emptied(first(content, Tc.class));
			content.clear();
			content.add(new ObjectFactory().createCTSdtContentCellTc(tc));
		} else if (tbl != null && beside == null) {
			Tr tr = first(tbl.getContent(), Tr.class);
			Tc tc = emptied(tr == null ? null : first(tr.getContent(), Tc.class));
			if (tr == null) tr = new ObjectFactory().createTr();
			tr.getContent().clear();
			tr.getContent().add(new ObjectFactory().createTrTc(tc));
			tbl.getContent().clear();
			tbl.getContent().add(tr);
			content.clear();
			content.add(tbl);
		} else if (tbl != null || beside != null) {
			P p = beside == null ? new ObjectFactory().createP() : beside;
			p.getContent().clear();
			content.clear();
			content.add(p);
		} else {
			R r = first(content, R.class);
			content.clear();
			if (r != null) {
				r.getContent().clear();
				content.add(r);
			}
		}
		log.warn("Content control linked to " + pr.getDataBinding().getXpath() + " held more than one value's place: repaired as Word does, and its other content (text, pictures, controls) taken out");
	}

	/** Word shows a linked rich-text control as plain text, and saves it so. */
	private static void plainText(SdtPr pr) {
		List<Object> props = pr.getRPrOrAliasOrLock();
		for (int i = 0; i < props.size(); i++) {
			if ("richText".equals(Extractor.name(props.get(i)))) props.set(i, new ObjectFactory().createSdtPrText(new ObjectFactory().createCTSdtText()));
		}
	}

	/** A cell with its properties, its first paragraph's too, and no text. */
	private static Tc emptied(Tc tc) {
		if (tc == null) tc = Context.getWmlObjectFactory().createTc();
		P p = first(tc.getContent(), P.class);
		if (p == null) p = Context.getWmlObjectFactory().createP();
		p.getContent().clear();
		if (tc.getTcPr() != null) {
			tc.getTcPr().setGridSpan(null);
			tc.getTcPr().setVMerge(null);
		}
		tc.getContent().clear();
		tc.getContent().add(p);
		return tc;
	}

	/** The first object of a type, through content controls and tables' own containers but not through a cell or a paragraph. */
	private static <T> T first(List<Object> content, Class<T> type) {
		for (Object o : content) {
			Object v = XmlUtils.unwrap(o);
			if (type.isInstance(v)) return type.cast(v);
			if (v instanceof SdtElement && ((SdtElement) v).getSdtContent() != null) {
				T inner = first(((SdtElement) v).getSdtContent().getContent(), type);
				if (inner != null) return inner;
			} else if (v instanceof Tr && type != Tr.class && type == Tc.class) {
				T inner = first(((Tr) v).getContent(), type);
				if (inner != null) return inner;
			}
		}
		return null;
	}

	private static void replace(SdtElement sdt, List<Object> with) {
		Object parent = ((org.jvnet.jaxb.lang.Child) sdt).getParent();
		if (!(parent instanceof ContentAccessor)) return;
		List<Object> siblings = ((ContentAccessor) parent).getContent();
		for (int i = 0; i < siblings.size(); i++) {
			if (XmlUtils.unwrap(siblings.get(i)) == sdt) {
				siblings.remove(i);
				siblings.addAll(i, with);
				return;
			}
		}
	}

	private static String storedText(SdtElement sdt) {
		java.io.StringWriter out = new java.io.StringWriter();
		try {
			for (Object o : sdt.getSdtContent().getContent()) org.docx4j.TextUtils.extractText(o, out);
		} catch (Exception e) {
			log.debug(e.getMessage(), e);
		}
		return out.toString();
	}
}
