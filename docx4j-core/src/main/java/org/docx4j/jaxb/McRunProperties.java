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
package org.docx4j.jaxb;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.xml.namespace.QName;

import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBIntrospector;
import jakarta.xml.bind.Marshaller;
import jakarta.xml.bind.Unmarshaller;
import jakarta.xml.bind.annotation.XmlType;

import org.docx4j.XmlUtils;
import org.docx4j.mce.AlternateContent;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.wml.CTParaRPrOriginal;
import org.docx4j.wml.CTRPrChange;
import org.docx4j.wml.ParaRPr;
import org.docx4j.wml.RFonts;
import org.docx4j.wml.RPr;
import org.jvnet.jaxb.lang.Child;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * An {@code mc:AlternateContent} in run properties (CR-091): in a run's or a style's {@code w:rPr}, in the
 * defaults', a paragraph mark's, and in a tracked change's original ({@code w:rPrChange/w:rPr}).  Word writes one
 * around {@code w:rFonts} on every run holding a {@code w16se:symEx} (an emoji), and reads one in any run
 * properties, for any property: the first {@code mc:Choice} whose namespaces it understands, else the
 * {@code mc:Fallback} (WD REQ-302), as if the element were replaced where it stands by that branch's children, so
 * that where a property is also given plainly the later in document order applies (REQ-322).  Measured on the Word
 * bridge, sets symex1 to symex4, 28 November 2026.
 *
 * <p>The schema admits the element in each of these ({@code EG_RPrBase}), and an unmarshal resolves it as it is
 * read, through the unmarshal listener (a part's, and {@link org.docx4j.XmlUtils}'), in either {@link McLoadMode}: in
 * {@link RPr} and {@link ParaRPr} the selected branch's properties are applied as the element's own unmarshal ends,
 * over those read before it, and JAXB then sets those after it over them; the element is removed as its container's
 * ends.  In {@link CTRPrChange.RPr} and {@link CTParaRPrOriginal}, whose properties are one list in document order,
 * the branch's children replace the element in place.  A loaded document's run properties therefore hold no element,
 * and a save writes the selected branch's properties plainly, as Word's own save does.</p>
 *
 * <p>A property the branch gives twice is read as Word reads it in every part and in the list forms: the later wins,
 * and a {@code w:rFonts} is merged over the earlier, as is a branch's {@code w:rFonts} over one read before the
 * element, in a run's run properties or a mark's (the Word bridge's check 86 and round reparts-w1, 20 December
 * 2026).  A property given twice plainly, outside any element, is CR-079's ({@link RepeatedChildren}).</p>
 *
 * <p>Where a part is read through the preprocessor and a binder, the Choice's {@code Requires} prefixes are matched
 * through docx4j's conventional prefix table, the source's bindings not yet being recorded when the element is
 * resolved; and the binder's DOM keeps the element, as it keeps CR-051's.</p>
 *
 * <p>Built in memory, the element is written as built, but the same session's readers of run properties (style
 * resolution, the font selector, the exporters) don't look inside it: {@link #resolve(Object)} applies it as a save
 * and reload would.</p>
 *
 * @since 17.3.7 (CR-091)
 */
public final class McRunProperties {

	private static final Logger log = LoggerFactory.getLogger(McRunProperties.class);

	private McRunProperties() {}

	/** Whether the object is one of the run properties the schema admits the element in. */
	public static boolean isRunProperties(Object o) {
		return o instanceof RPr || o instanceof ParaRPr || o instanceof CTRPrChange.RPr || o instanceof CTParaRPrOriginal;
	}

	/**
	 * Resolves the {@code mc:AlternateContent} in these run properties as a save and reload would: the branch WD
	 * REQ-302 selects.  A save writes the element after the properties the class orders before it ({@code w:rStyle};
	 * in a paragraph mark's, the revision marks too) and before the rest, so a branch's property applies over one of
	 * the former, but a plain one of the latter wins (a plain {@code w:rFonts} merged over the branch's, as the main
	 * document part's load merges a repeated one).  In a tracked original's list each element is replaced in place.
	 * For a caller that builds the element and reads the properties in the same session; a load needs no call.
	 *
	 * @param runProperties an {@link RPr}, {@link ParaRPr}, {@link CTRPrChange.RPr} or {@link CTParaRPrOriginal};
	 *     anything else is left alone
	 */
	public static void resolve(Object runProperties) {
		if (!(runProperties instanceof RPr || runProperties instanceof ParaRPr)) {
			replaceInList(runProperties);
			return;
		}
		AlternateContent ac = element(runProperties);
		if (ac == null) return;
		Set<String> before = writtenBefore(runProperties.getClass());
		for (Map.Entry<RepeatedChildren.Accessor, Object> e : values(selectedChildren(ac), runProperties.getClass()).entrySet()) {
			RepeatedChildren.Accessor a = e.getKey();
			Object value = e.getValue();
			try {
				Object current = a.getter.invoke(runProperties);
				if (current != null && !before.contains(property(a))) {
					// a plain property, written after the element: it wins
					if (value instanceof RFonts && runProperties instanceof RPr) RepeatedChildren.merge(value, current);
					continue;
				}
				set(runProperties, a, value);
			} catch (ReflectiveOperationException ex) {
				log.warn("Couldn't apply " + a.getter.getName() + " from an mc:AlternateContent in a " + runProperties.getClass().getSimpleName() + ": " + ex);
			}
		}
		removeElement(runProperties);
	}

	// --- from the unmarshal listeners ----------------------------------------------------------------------------

	/**
	 * For an unmarshal listener's {@code afterUnmarshal}: an element in run properties resolved as its own unmarshal
	 * ends, and run properties left with none as theirs ends.  The same in every part.
	 */
	static void afterUnmarshal(Object target, Object parent) {
		if (target instanceof AlternateContent) {
			Object container = parent != null ? parent : ((AlternateContent) target).getParent();
			if (container instanceof RPr || container instanceof ParaRPr) apply((AlternateContent) target, container);
		} else if (target instanceof RPr || target instanceof ParaRPr) {
			removeElement(target);
		} else if (isRunProperties(target)) {
			replaceInList(target);
		}
	}

	// --- the work ------------------------------------------------------------------------------------------------

	private static AlternateContent element(Object props) {
		if (props instanceof RPr) return ((RPr) props).getAlternateContent();
		if (props instanceof ParaRPr) return ((ParaRPr) props).getAlternateContent();
		return null;
	}

	private static void removeElement(Object props) {
		if (props instanceof RPr && ((RPr) props).getAlternateContent() != null) ((RPr) props).setAlternateContent(null);
		if (props instanceof ParaRPr && ((ParaRPr) props).getAlternateContent() != null) ((ParaRPr) props).setAlternateContent(null);
	}

	/** The class's properties a branch can give: its single-valued ones, the element itself aside. */
	private static List<RepeatedChildren.Accessor> properties(Class<?> c) {
		List<RepeatedChildren.Accessor> found = PROPERTIES.get(c);
		if (found != null) return found;
		found = new ArrayList<RepeatedChildren.Accessor>();
		for (RepeatedChildren.Accessor a : RepeatedChildren.accessors(c)) {
			if (!AlternateContent.class.equals(a.getter.getReturnType())) found.add(a);
		}
		PROPERTIES.put(c, found);
		return found;
	}

	private static final Map<Class<?>, List<RepeatedChildren.Accessor>> PROPERTIES = new ConcurrentHashMap<Class<?>, List<RepeatedChildren.Accessor>>();

	private static List<Object> listForm(Object props) {
		if (props instanceof CTRPrChange.RPr) return ((CTRPrChange.RPr) props).getEGRPrBase();
		if (props instanceof CTParaRPrOriginal) return ((CTParaRPrOriginal) props).getEGRPrBase();
		return null;
	}

	/** The branch WD REQ-302 selects: the first Choice whose namespaces are understood, else the Fallback, else none. */
	private static List<Object> selectedChildren(AlternateContent ac) {
		Object branch = McSelection.selectedBranch(McPurpose.TEXT, ac);
		if (branch instanceof AlternateContent.Choice) return ((AlternateContent.Choice) branch).getAny();
		if (branch instanceof AlternateContent.Fallback) return ((AlternateContent.Fallback) branch).getAny();
		return Collections.emptyList();
	}

	/**
	 * On load, the selected branch's properties set over what the target holds (the properties read before the
	 * element), a {@code w:rFonts} merged over the earlier, as Word merges one given twice.
	 */
	private static void apply(AlternateContent ac, Object target) {
		List<Object> children = selectedChildren(ac);
		if (children.isEmpty()) return;
		for (Map.Entry<RepeatedChildren.Accessor, Object> e : values(children, target.getClass()).entrySet()) {
			RepeatedChildren.Accessor a = e.getKey();
			Object value = e.getValue();
			try {
				mergeFonts(value, a.getter.invoke(target));
				set(target, a, value);
			} catch (ReflectiveOperationException ex) {
				log.warn("Couldn't apply " + a.getter.getName() + " from an mc:AlternateContent in a " + target.getClass().getSimpleName() + ": " + ex);
			}
		}
	}

	private static void set(Object target, RepeatedChildren.Accessor a, Object value) throws ReflectiveOperationException {
		if (value instanceof Child) ((Child) value).setParent(target);
		a.setter.invoke(target, value);
	}

	/** A {@code w:rFonts} given after another: the earlier's fonts kept where the later names none (WD REQ-322). */
	private static void mergeFonts(Object later, Object earlier) {
		if (later instanceof RFonts && earlier instanceof RFonts && later != earlier) RepeatedChildren.merge(earlier, later);
	}

	/**
	 * Each property the branch gives, by the accessor that sets it. Children that are objects each of a type only one
	 * property takes ({@code w:rFonts}, {@code w:color}: Word's emoji pair) are taken as they are; otherwise the branch
	 * is read through JAXB as run properties of the target's class, which names each child by its element, and resolves
	 * an element nested in the branch and merges a property the branch repeats as Word does.
	 */
	private static Map<RepeatedChildren.Accessor, Object> values(List<Object> children, Class<?> c) {
		Map<Class<?>, RepeatedChildren.Accessor> byType = uniqueByType(c);
		Map<RepeatedChildren.Accessor, Object> values = new LinkedHashMap<RepeatedChildren.Accessor, Object>();
		boolean direct = true;
		for (Object child : children) {
			RepeatedChildren.Accessor a = child instanceof Element || child instanceof JAXBElement ? null : byType.get(child.getClass());
			if (a == null || values.containsKey(a)) {
				direct = false;
				break;
			}
			values.put(a, child);
		}
		if (direct) return values;
		values.clear();
		Object fresh = read(children, c);
		if (fresh == null) return values;
		for (RepeatedChildren.Accessor a : properties(c)) {
			try {
				Object v = a.getter.invoke(fresh);
				if (v != null) values.put(a, v);
			} catch (ReflectiveOperationException ex) {
				log.warn("Couldn't read " + a.getter.getName() + " from an mc:AlternateContent's branch: " + ex);
			}
		}
		return values;
	}

	private static final Map<Class<?>, Map<Class<?>, RepeatedChildren.Accessor>> UNIQUE = new ConcurrentHashMap<Class<?>, Map<Class<?>, RepeatedChildren.Accessor>>();

	/** The properties of this class whose type no other property of it has. */
	private static Map<Class<?>, RepeatedChildren.Accessor> uniqueByType(Class<?> c) {
		Map<Class<?>, RepeatedChildren.Accessor> found = UNIQUE.get(c);
		if (found != null) return found;
		Map<Class<?>, RepeatedChildren.Accessor> byType = new HashMap<Class<?>, RepeatedChildren.Accessor>();
		Map<Class<?>, Integer> count = new HashMap<Class<?>, Integer>();
		for (RepeatedChildren.Accessor a : properties(c)) {
			Class<?> t = a.getter.getReturnType();
			count.merge(t, 1, Integer::sum);
			byType.put(t, a);
		}
		byType.keySet().removeIf(t -> count.get(t) > 1);
		UNIQUE.put(c, byType);
		return byType;
	}

	private static final Map<Class<?>, Set<String>> BEFORE = new ConcurrentHashMap<Class<?>, Set<String>>();

	/** The properties the class's {@code propOrder} puts before the element, by lower-cased name: what a save writes first. */
	private static Set<String> writtenBefore(Class<?> c) {
		Set<String> found = BEFORE.get(c);
		if (found != null) return found;
		found = new HashSet<String>();
		XmlType type = c.getAnnotation(XmlType.class);
		if (type != null) {
			List<String> order = Arrays.asList(type.propOrder());
			int at = order.indexOf("alternateContent");
			for (int i = 0; i < at; i++) found.add(order.get(i).toLowerCase(java.util.Locale.ROOT));
		}
		BEFORE.put(c, found);
		return found;
	}

	/** An accessor's property name, lower-cased ({@code getRStyle} gives {@code rstyle}). */
	private static String property(RepeatedChildren.Accessor a) {
		String n = a.getter.getName();
		return (n.startsWith("get") ? n.substring(3) : n.startsWith("is") ? n.substring(2) : n).toLowerCase(java.util.Locale.ROOT);
	}

	/**
	 * The branch's children read through JAXB as run properties of this class, from a {@code w:rPr} holding them, with
	 * this class's listener: an element nested in the branch is resolved, and a property the branch repeats is read as
	 * Word reads it, the later winning, a {@code w:rFonts} merged over the earlier (in a list form, by
	 * {@link #replaceInList}).
	 */
	private static Object read(List<Object> children, Class<?> c) {
		try {
			Document doc = XmlUtils.getNewDocumentBuilder().newDocument();
			Element wrapper = doc.createElementNS(Namespaces.NS_WORD12, "w:rPr");
			doc.appendChild(wrapper);
			Marshaller m = null;
			for (Object child : children) {
				if (child instanceof Element) {
					wrapper.appendChild(doc.importNode((Element) child, true));
				} else {
					if (m == null) m = Context.jc.createMarshaller();
					m.marshal(child, wrapper);
				}
			}
			Unmarshaller u = Context.jc.createUnmarshaller();
			u.setEventHandler(event -> {
				if (log.isDebugEnabled()) log.debug("In an mc:AlternateContent's branch in run properties, skipped: " + event.getMessage());
				return true;
			});
			u.setListener(new Unmarshaller.Listener() {
				@Override
				public void afterUnmarshal(Object target, Object parent) {
					// as each child completes, its parent still holds the copy before it
					if (target instanceof RFonts && parent instanceof RPr) mergeFonts(target, ((RPr) parent).getRFonts());
					if (target instanceof RFonts && parent instanceof ParaRPr) mergeFonts(target, ((ParaRPr) parent).getRFonts());
					McRunProperties.afterUnmarshal(target, parent);
				}
			});
			return u.unmarshal(wrapper, c).getValue();
		} catch (Exception e) {
			log.warn("Couldn't read an mc:AlternateContent's branch in run properties: " + e.getMessage());
			return null;
		}
	}

	/**
	 * In a list form, each element replaced in place by its selected branch's children, as that list's items, a
	 * property the branch gives twice once: the later, a {@code w:rFonts} merged over the earlier (Word's save, check 86
	 * P6 and round reparts-w1).  The list's own items, outside the element, are left as they are.
	 */
	private static void replaceInList(Object props) {
		List<Object> list = listForm(props);
		if (list == null) return;
		for (int i = 0; i < list.size(); i++) {
			if (!(XmlUtils.unwrap(list.get(i)) instanceof AlternateContent)) continue;
			List<Object> children = selectedChildren((AlternateContent) XmlUtils.unwrap(list.get(i)));
			List<Object> items = Collections.emptyList();
			if (!children.isEmpty()) {
				Object fresh = read(children, props.getClass());
				if (fresh != null) items = onceEach(listForm(fresh));
			}
			list.remove(i);
			for (Object item : items) {
				Object u = XmlUtils.unwrap(item);
				if (u instanceof Child) ((Child) u).setParent(props);
			}
			list.addAll(i, items);
			i += items.size() - 1;
		}
	}

	/** A list's items with each element name once, at its last place: the later copy, a {@code w:rFonts} merged over the earlier. */
	private static List<Object> onceEach(List<Object> items) {
		JAXBIntrospector names = Context.jc.createJAXBIntrospector();
		Map<QName, Object> later = new HashMap<QName, Object>();
		List<Object> kept = new ArrayList<Object>();
		for (int i = items.size() - 1; i >= 0; i--) {
			Object item = items.get(i);
			QName name = names.getElementName(item);
			Object after = name == null ? null : later.get(name);
			if (after == null) {
				if (name != null) later.put(name, item);
				kept.add(0, item);
			} else {
				mergeFonts(XmlUtils.unwrap(after), XmlUtils.unwrap(item));
			}
		}
		return kept;
	}
}
