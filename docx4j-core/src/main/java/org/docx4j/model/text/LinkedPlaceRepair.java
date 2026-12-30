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

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.docx4j.TraversalUtil;
import org.docx4j.TraversalUtil.CallbackImpl;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.jaxb.McMode;
import org.docx4j.model.datastorage.BindingHandler;
import org.docx4j.model.datastorage.BindingTraverserNonXSLT;
import org.docx4j.model.datastorage.LinkedDocument;
import org.docx4j.model.datastorage.LinkedPlace;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.io3.RepairMode;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart;
import org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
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
import org.opendope.xpaths.Xpaths;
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

	/** Whether this is on a copy, to see what would be repaired. */
	private final boolean trial;

	private LinkedPlaceRepair(WordprocessingMLPackage pkg) {
		this(pkg, false);
	}

	private LinkedPlaceRepair(WordprocessingMLPackage pkg, boolean trial) {
		this.trial = trial;
		this.pkg = pkg;
		this.values = new BoundValues(pkg);
	}

	/** Whether the package is one to be read, and bound, as Word's repair leaves it: not {@code all}, since this repair deletes text. */
	public static boolean isAskedFor(org.docx4j.openpackaging.packages.OpcPackage pkg) {
		RepairMode mode = pkg.getRepairMode() != null ? pkg.getRepairMode() : RepairMode.fromProperty();
		return mode == RepairMode.WORD;
	}

	/** Repairs the controls in a part's content (a document, header or footer), as Word does but for the value, which binding writes. */
	public static void apply(WordprocessingMLPackage pkg, Object content) {
		new LinkedPlaceRepair(pkg).all(content, false);
	}

	/**
	 * What a save does where the caller chose a repair mode when opening the file ({@code OpcPackage.isRepairModeChosen()}), so
	 * that Word opens the saved file without asking and shows what that mode reads: under {@code word}, Word's repair, the value
	 * written too; under {@code all}, each control and all its content kept, and its link and type taken off.
	 *
	 * <p>The package in memory is changed. A part never read is looked at on a copy first, and read for good only if something
	 * in it is to be repaired, so any other is still written byte for byte.
	 */
	public static void beforeSave(WordprocessingMLPackage pkg) {
		boolean links = pkg.getRepairMode() == RepairMode.ALL, any = false;
		for (Part part : new ArrayList<Part>(pkg.getParts().getParts().values())) {
			if (!(part instanceof MainDocumentPart || part instanceof HeaderPart || part instanceof FooterPart || part instanceof FootnotesPart
					|| part instanceof EndnotesPart || part instanceof CommentsPart)) continue;
			JaxbXmlPart<?> story = (JaxbXmlPart<?>) part;
			try {
				if (!story.isUnmarshalled() && !needsRepair(pkg, story, links)) continue;
				List<SdtElement> repaired = new LinkedPlaceRepair(pkg).all(story.getContents(), links);
				any |= !repaired.isEmpty();
				if (!links && !repaired.isEmpty()) fill(pkg, story, repaired);
			} catch (Exception e) {
				log.warn("Couldn't look for content controls to repair in " + part.getPartName().getName() + ", which is saved as it is: " + e.getMessage(), e);
			}
		}
		if (any && pkg.getRelationshipsPart().getRelationshipByType(Namespaces.DIGITAL_SIGNATURE_ORIGIN) != null) {
			log.warn("The package is signed, and its repair changes it: its signatures will no longer verify. Remove them, or sign it again.");
		}
	}

	/** Whether a part not read yet has something to repair, by a copy of it; first by its bytes, which most parts are told by. */
	private static boolean needsRepair(WordprocessingMLPackage pkg, JaxbXmlPart<?> part, boolean links) throws Exception {
		if (pkg.getSourcePartStore() == null) return true;
		byte[] bytes;
		try (InputStream is = pkg.getSourcePartStore().loadPart(part.getPartName().getName().substring(1))) {
			if (is == null) return false;
			bytes = is.readAllBytes();
		}
		String xml = new String(bytes, StandardCharsets.ISO_8859_1);
		boolean utf16 = bytes.length > 1 && (bytes[0] == (byte) 0xFE || bytes[0] == (byte) 0xFF || bytes[0] == 0 || bytes[1] == 0);
		if (!utf16 && !xml.contains("dataBinding")) return false;
		JaxbXmlPart<?> copy = part.getClass().getConstructor(PartName.class).newInstance(part.getPartName());
		copy.setPackage(pkg);
		return !new LinkedPlaceRepair(pkg, true).all(copy.unmarshal(new ByteArrayInputStream(bytes)), links).isEmpty();
	}

	private static void fill(WordprocessingMLPackage pkg, JaxbXmlPart<?> part, List<SdtElement> controls) throws Docx4JException {
		Map<String, Xpaths.Xpath> xpaths = new HashMap<String, Xpaths.Xpath>();
		if (pkg.getMainDocumentPart().getXPathsPart() != null) {
			for (Xpaths.Xpath xpath : pkg.getMainDocumentPart().getXPathsPart().getContents().getXpath()) xpaths.put(xpath.getId(), xpath);
		}
		BindingHandler.getHyperlinkResolver().activateHyperlinkStyle(pkg);
		for (SdtElement sdt : controls) {
			new BindingTraverserNonXSLT().traverseToBind(part, new ArrayList<Object>(Collections.singletonList(sdt)), xpaths);
		}
	}

	/** Repairs every control that wants it, the outer before the inner, and gives those left to write the value in. */
	private List<SdtElement> all(Object content, boolean links) {
		List<SdtElement> repaired = new ArrayList<SdtElement>();
		for (SdtElement sdt = next(content); sdt != null; sdt = next(content)) {
			if (links) {
				if (unlink(sdt)) repaired.add(sdt);
			} else {
				repaired.addAll(repair(sdt));
			}
		}
		return repaired;
	}

	/** Takes off the link, and with it the type, of a control Word would repair: it is then a rich-text one, which may hold anything. */
	private boolean unlink(SdtElement sdt) {
		kept.add(sdt);
		SdtPr pr = sdt.getSdtPr();
		if (pr.getDataBinding() == null) return false; // a link by an od: tag isn't Word's
		if (LinkedDocument.mayBe(pr)) {
			// one linked by w15:dataBinding, with no type: where the value is a document it is Word's own rich-text mapping, which works; where
			// it is plain text Word writes it over all the control holds, without asking (round cr049-e); where there is none, nothing is written
			String value = values.value(pr.getDataBinding());
			if (value == null || LinkedDocument.is(value)) return false;
		}
		for (Iterator<Object> it = pr.getRPrOrAliasOrLock().iterator(); it.hasNext();) {
			if (LINK_AND_TYPES.contains(Extractor.name(it.next()))) it.remove();
		}
		warn("Content control " + nameOf(pr) + " held more than one value's place: its link to the data was taken off, and its content kept");
		return true;
	}

	private static final Set<String> LINK_AND_TYPES = Set.of("dataBinding", "text", "date", "dropDownList", "comboBox", "checkbox");

	private void warn(String message) {
		if (!trial) log.warn(message);
	}

	private static String nameOf(SdtPr pr) {
		for (Object o : pr.getRPrOrAliasOrLock()) {
			Object v = XmlUtils.unwrap(o);
			if (v instanceof SdtPr.Alias && ((SdtPr.Alias) v).getVal() != null && !((SdtPr.Alias) v).getVal().isEmpty()) return "\"" + ((SdtPr.Alias) v).getVal() + "\"";
		}
		return pr.getTag() != null && pr.getTag().getVal() != null && !pr.getTag().getVal().isEmpty() ? "tagged \"" + pr.getTag().getVal() + "\"" : "with no title or tag";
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

	/** Word's repair of one control; the control or controls left to write a value in, none where Word keeps the content. */
	private List<SdtElement> repair(SdtElement sdt) {
		kept.add(sdt); // once is enough, whatever comes of it
		SdtElement left = sdt;
		SdtPr pr = sdt.getSdtPr();
		String value = BoundValues.showsText(pr) ? values.value(pr.getDataBinding()) : null;
		if (value != null) value = BoundValues.shown(pr, value, pkg, null);
		if (value == null || values.hasElements(pr.getDataBinding(), pr.getDataBinding().getXpath())) return Collections.emptyList();
		boolean placeholder = Extractor.showingPlaceholder(pr);
		String stored = storedText(sdt);
		if (value.equals(placeholder ? "" : stored)) return Collections.emptyList(); // Word keeps the content

		List<Object> content = sdt.getSdtContent().getContent();
		if (LinkedPlace.holdsOnlyAControl(sdt) && !LinkedDocument.mayBe(pr)) { // linked by w15:dataBinding with no type, the outer value is what Word leaves
			List<SdtElement> inner = new ArrayList<SdtElement>();
			for (Object o : content) if (XmlUtils.unwrap(o) instanceof SdtElement) inner.add((SdtElement) XmlUtils.unwrap(o));
			replace(sdt, new ArrayList<Object>(content)); // the inner control is what is left
			warn("Content control " + nameOf(pr) + " held only another control: repaired as Word does, and taken from round it");
			return inner;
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
			if (tr == null) return Collections.emptyList();
			CTSdtCell cell = new ObjectFactory().createCTSdtCell();
			cell.setSdtPr(pr);
			cell.setSdtContent(new CTSdtContentCell());
			cell.getSdtContent().getContent().add(new ObjectFactory().createCTSdtContentCellTc(emptied(first(tr.getContent(), Tc.class))));
			tr.getContent().clear();
			tr.getContent().add(new ObjectFactory().createTrSdt(cell));
			left = cell;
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
		warn("Content control " + nameOf(pr) + ", linked to " + pr.getDataBinding().getXpath() + ", held more than one value's place: repaired as Word does, and its content"
				+ " (text, pictures, controls) taken out but for the place of the value. It held: " + (stored.length() > 80 ? stored.substring(0, 80) + "..." : stored));
		return Collections.singletonList(left);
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
