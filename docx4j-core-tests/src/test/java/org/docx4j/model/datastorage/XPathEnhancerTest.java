package org.docx4j.model.datastorage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.docx4j.model.datastorage.XPathEnhancerParser;
import org.junit.Test;

public class XPathEnhancerTest {

	private final static XPathConfiguration SIMPLE = new XPathConfiguration(
			"/prefix", 12);

	
	@Test
	public void testExtensions() {

		assertUnchanged(SIMPLE, "/somewhere/else");
		assertUnchanged(SIMPLE, "/short");
		assertUnchanged(SIMPLE, "/");

		assertChanged(SIMPLE, "/prefix", "/prefix[12]");
		assertChanged(SIMPLE, "/prefix/further", "/prefix[12]/further");
		assertChanged(SIMPLE, "/prefix/further/@hand",
				"/prefix[12]/further/@hand");

		assertUnchanged(SIMPLE, "string(/prefi/*[5])='got'");
		assertChanged(
				SIMPLE,
				"string(/prefix/property) = 'wisdom' and boolean(/prefix/imaginary)",
				"string(/prefix[12]/property) = 'wisdom' and boolean(/prefix[12]/imaginary)");
		
	}

	@Test
	public void testPositionFunctionPredicates() {

		// A predicate at the repeat step which uses last() or position() is a
		// deliberate reference to a specific item of the repeated collection,
		// so the path is left alone (see discussion 691)
		assertUnchanged(SIMPLE, "/prefix[last()]");
		assertUnchanged(SIMPLE, "/prefix[last()]/further");
		assertUnchanged(SIMPLE, "/prefix[last()-1]/further");
		assertUnchanged(SIMPLE, "/prefix[position()=last()]/further");
		assertUnchanged(SIMPLE, "string(/prefix[last()]/property) = 'wisdom'");
		assertUnchanged(SIMPLE, "/prefix[@type='a'][last()]/further");

		// ... but last()/position() deeper in the path is relative to the
		// current instance, so the path is still contextualized
		assertChanged(SIMPLE, "/prefix/further[last()]",
				"/prefix[12]/further[last()]");

		// and a numeric predicate still means the current instance
		// (sample-based authoring convention)
		assertChanged(SIMPLE, "/prefix[1]/further", "/prefix[12][1]/further");
	}

	/** An element whose name starts with the repeated element's name is another element; what is under the repeated one isn't. */
	@Test
	public void testNamesWhichStartAlike() {

		XPathConfiguration item = new XPathConfiguration("/root[1]/item", 2);
		for (String other : new String[] { "/root[1]/itemCount[1]", "/root[1]/items/item[1]", "/root[1]/item-total[1]", "/root[1]/item.x",
				"/root[1]/item_y", "/root[1]/item2", "/root[1]/item\u00e9", "/root[1]/total[1]", "count(/root[1]/itemCount)" }) {
			assertUnchanged(item, other);
		}
		assertChanged(item, "/root[1]/item", "/root[1]/item[2]");
		assertChanged(item, "/root[1]/item/foo", "/root[1]/item[2]/foo");
		assertChanged(item, "/root[1]/item[1]/foo", "/root[1]/item[2][1]/foo");
		assertChanged(item, "/root[1]/item[1]/@id", "/root[1]/item[2][1]/@id");
		assertChanged(item, "/root[1]/item[1]/foo[1]/bar[1]", "/root[1]/item[2][1]/foo[1]/bar[1]");
		assertChanged(item, "/root[1]/item[1]/item-total[1]", "/root[1]/item[2][1]/item-total[1]");
		assertChanged(item, "/root[1]/item [1]/foo", "/root[1]/item[2] [1]/foo");
		assertChanged(item, "count(/root[1]/item[1]/sub)>0", "count(/root[1]/item[2][1]/sub)>0");
		assertChanged(item, "/root[1]/item|/root[1]/itemCount", "/root[1]/item[2]|/root[1]/itemCount");
		assertChanged(item, "string(/root[1]/item[1]/foo)='x' and /root[1]/itemCount[1]>1",
				"string(/root[1]/item[2][1]/foo)='x' and /root[1]/itemCount[1]>1");

		// a repeat in it: its own path is the one rewritten for the item
		XPathConfiguration sub = new XPathConfiguration("/root[1]/item[2][1]/sub", 3);
		assertChanged(sub, "/root[1]/item[2][1]/sub[1]/z[1]", "/root[1]/item[2][1]/sub[3][1]/z[1]");
		assertUnchanged(sub, "/root[1]/item[2][1]/subtotal[1]");
	}

	@Test
	public void testComplicated() {

		// repeating basket
		XPathConfiguration COMPLICATED = new XPathConfiguration("/doc[17]/baskets/basket", 78);
		
		assertChanged(COMPLICATED, "/doc[17]/baskets/basket/hay", 
								   "/doc[17]/baskets/basket[78]/hay");
	}

	@Test
	public void testNoWildcard1() {

		// repeating properties
		XPathConfiguration WILDCARD = new XPathConfiguration(
				OpenDoPEHandler.getRepeatXpathBase("/yaml/components[1]/schemas[1]/foo[1]/properties[1]"), 78);
		
		assertChanged(WILDCARD, "/yaml/components[1]/schemas[1]/foo[1]/properties[1]", 
								"/yaml/components[1]/schemas[1]/foo[1]/properties[78][1]"); // not ideal, but ok
		
		assertChanged(WILDCARD, "/yaml/components[1]/schemas[1]/foo[1]/properties", 
								"/yaml/components[1]/schemas[1]/foo[1]/properties[78]");
		
	}	

	@Test
	public void testWildcardMiddle1() {

		// repeating properties
		XPathConfiguration WILDCARD = new XPathConfiguration(
				OpenDoPEHandler.getRepeatXpathBase("/yaml/components[1]/schemas[1]/*/properties[1]"), 78);
		
		assertChanged(WILDCARD, "/yaml/components[1]/schemas[1]/*/properties[1]", 
								"/yaml/components[1]/schemas[1]/*/properties[78][1]"); // not ideal, but ok
	}
	
	@Test
	public void testWildcardMiddle2() {

		// repeating properties
		XPathConfiguration WILDCARD = new XPathConfiguration(
				OpenDoPEHandler.getRepeatXpathBase("/yaml/components[1]/schemas[1]/*[1]/properties[1]"), 78);
		
		assertChanged(WILDCARD, "/yaml/components[1]/schemas[1]/*[1]/properties[1]", 
								"/yaml/components[1]/schemas[1]/*[1]/properties[78][1]"); // not ideal, but ok

	}

	@Test
	public void testWildcardEnd1() {

		// repeating wildcard
		XPathConfiguration WILDCARD = new XPathConfiguration(
				OpenDoPEHandler.getRepeatXpathBase("/yaml/components[1]/schemas[1]/*"), 78);

		assertChanged(WILDCARD, "/yaml/components[1]/schemas[1]/*", 
								"/yaml/components[1]/schemas[1]/*[78]"); 
		
		assertChanged(WILDCARD, "/yaml/components[1]/schemas[1]/*/properties[1]", 
								"/yaml/components[1]/schemas[1]/*[78]/properties[1]"); 
	}

	@Test
	public void testWildcardEnd2() {

		// repeating wildcard
		XPathConfiguration WILDCARD = new XPathConfiguration(
				OpenDoPEHandler.getRepeatXpathBase("/yaml/components[1]/schemas[1]/*[1]"), 78);

		assertChanged(WILDCARD, "/yaml/components[1]/schemas[1]/*[1]", 
								"/yaml/components[1]/schemas[1]/*[78][1]"); // not ideal, but ok
		
		assertChanged(WILDCARD, "/yaml/components[1]/schemas[1]/*[1]/properties[1]", 
								"/yaml/components[1]/schemas[1]/*[78][1]/properties[1]");  // not ideal, but ok
	}
	
	private void assertUnchanged(final XPathConfiguration config,
			final String xpath) {
		assertEquals(xpath, enhance(config, xpath));
	}

	private void assertChanged(final XPathConfiguration config,
			final String xpath, final String newVersion) {
		String enhanced = enhance(config, xpath);
		assertFalse(xpath.equals(enhanced));
		if (newVersion != null) {
//			System.out.println("Expected: " + newVersion);
//			System.out.println("Got     : " + enhanced);
			assertEquals(newVersion, enhanced);
		}
	}

	private String enhance(final XPathConfiguration config, final String xpath) {
		final String enhanced = XPathEnhancerParser.enhanceXPath(
				config.getPrefix(), config.getIndex(), xpath);
		return enhanced;
	}
}
