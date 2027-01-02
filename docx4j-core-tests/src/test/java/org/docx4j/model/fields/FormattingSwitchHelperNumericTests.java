package org.docx4j.model.fields;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Locale;

import javax.xml.transform.TransformerException;

import org.docx4j.Docx4jProperties;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * The numeric picture ({@code \#}).  Since 17.3.8 (CR-089 phase 9, AQ2) each {@code #} before the decimal point with no
 * digit is a space, as Word writes it (round cr089-p9: {@code $#,##0.00} gives {@code $   0.00}; CR-067's merge probe,
 * M08: {@code $ 150.00}), where these expectations had none; a picture's sections are read ({@link #sections}).
 */
public class FormattingSwitchHelperNumericTests {
	
	private static Locale defaultLocale = null;
	
	@BeforeClass
    public static void setup() {
		defaultLocale = Locale.getDefault();
		Locale.setDefault(Locale.ENGLISH);
    }

    @AfterClass
    public static void tearDown() {
		Locale.setDefault(defaultLocale);
    }	
	
	@Test
	public void testNumberNotSpecified() throws TransformerException, Docx4JException {
		// \# without arg results in Error! Switch argument not specified.
		   SwitchTestData data = new SwitchTestData("\\# ", "123");
		   doit("MERGEFIELD", data, "Error! Switch argument not specified.");
		   doit("DOCPROPERTY", data, "Error! Switch argument not specified.");
	}
	
	@Test
	public void testNumber31() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# 00.00", "9");
	   doit("MERGEFIELD", data, "09.00");
	   doit("DOCPROPERTY", data, "09.00");
	} 
	 
	@Test
	public void testNumber32() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# 00.00", "9.006");
	   doit("MERGEFIELD", data, "09.01");
	   doit("DOCPROPERTY", data, "09.01");
	} 
	 
	@Test
	public void testNumber33() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# $###", "15");
	   doit("MERGEFIELD", data, "$ 15");
	   doit("DOCPROPERTY", data, "$ 15");
	} 
	 
	@Test
	public void testNumber34() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# ##.##", "9");
	   doit("MERGEFIELD", data, " 9");
	   doit("DOCPROPERTY", data, " 9");
	} 
	 
	@Test
	public void testNumber35() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# ##.##", "9.006");
	   doit("MERGEFIELD", data, " 9.01");
	   doit("DOCPROPERTY", data, " 9.01");
	} 
	 
	@Test
	public void testNumber36() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# ##.##0000", "9.006");
	   // each 0 after the point a digit (17.3.8, CR-089 phase 10; before, every place the first one's kind: " 9.006")
	   doit("MERGEFIELD", data, " 9.006000");
	   doit("DOCPROPERTY", data, " 9.006000");
	} 
	 
	@Test
	public void testNumber37() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# ##.##00#0", "9.006");
	   // each 0 a digit, a # on a trailing zero a space (Word, round cr089-at2: #,##0 with ',' the point is ",  0")
	   doit("MERGEFIELD", data, " 9.0060 0");
	   doit("DOCPROPERTY", data, " 9.0060 0");
	} 
	 
	@Test
	public void testNumber38() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# ####.0000", "123.456");
	   doit("MERGEFIELD", data, " 123.4560");
	   doit("DOCPROPERTY", data, " 123.4560");
	} 
	 
	@Test
	public void testNumber39() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# 0000.####", "123.456");
	   doit("MERGEFIELD", data, "0123.456");
	   doit("DOCPROPERTY", data, "0123.456");
	} 
	 
	@Test
	public void testNumber40() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# #.0000", "123.456");
	   doit("MERGEFIELD", data, "123.4560");
	   doit("DOCPROPERTY", data, "123.4560");
	} 
	 
	@Test
	public void testNumber41() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# 0.####", "123.456");
	   doit("MERGEFIELD", data, "123.456");
	   doit("DOCPROPERTY", data, "123.456");
	} 
	 
	 
	@Test
	public void testNumber44() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# 0.00x", "0.125678");
	   doit("MERGEFIELD", data, "0.126");
	   doit("DOCPROPERTY", data, "0.126");
	} 
	 
	@Test
	public void testNumber45() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# .x", "0.75");
	   doit("MERGEFIELD", data, ".8");
	   doit("DOCPROPERTY", data, ".8");
	} 
	 
	@Test
	public void testNumber46() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# .000x", "0.75");
	   doit("MERGEFIELD", data, ".7500");
	   doit("DOCPROPERTY", data, ".7500");
	} 
	 
	@Test
	public void testNumber47() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# .###x", "0.75");
	   doit("MERGEFIELD", data, ".75");
	   doit("DOCPROPERTY", data, ".75");
	} 
	 
	@Test
	public void testNumber48() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# .###x", ".75");
	   doit("MERGEFIELD", data, ".75");
	   doit("DOCPROPERTY", data, ".75");
	} 
	 
	 
	@Test
	public void testNumber55() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# 0.00xx", "0.125678");
	   doit("MERGEFIELD", data, "0.1257");
	   doit("DOCPROPERTY", data, "0.1257");
	} 
	 
	@Test
	public void testNumber56() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# 0.x0x", "0.125678");
	   doit("MERGEFIELD", data, "0.126");
	   doit("DOCPROPERTY", data, "0.126");
	} 
	 
	@Test
	public void testNumber57() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# $###.00", "95.4");
	   doit("MERGEFIELD", data, "$ 95.40");
	   doit("DOCPROPERTY", data, "$ 95.40");
	} 
	 
	 
	@Test
	public void testNumber60() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# $#,###,###", "2456800");
	   doit("MERGEFIELD", data, "$2,456,800");
	   doit("DOCPROPERTY", data, "$2,456,800");
	} 
	 
	@Test
	public void testNumber61() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# -##", "-10");
	   doit("MERGEFIELD", data, "-10");
	   doit("DOCPROPERTY", data, "-10");
	} 
	 
	@Test
	public void testNumber62() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# -##", "10");
	   doit("MERGEFIELD", data, "10");
	   doit("DOCPROPERTY", data, "10");
	} 
	 
	@Test
	public void testNumber63() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# +##", "10");
	   doit("MERGEFIELD", data, "10");
	   doit("DOCPROPERTY", data, "10");
	} 
	 
	@Test
	public void testNumber64() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# +##", "-10");
	   doit("MERGEFIELD", data, "-10");
	   doit("DOCPROPERTY", data, "-10");
	} 
	 
	@Test
	public void testNumber65() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# ##%", "33");
	   doit("MERGEFIELD", data, "33%");
	   doit("DOCPROPERTY", data, "33%");
	} 
	
	 
	@Test
	public void testNumber68() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# \"$##0.00 'is the sales tax'\"", "3.89");
	   doit("MERGEFIELD", data, "$  3.89 is the sales tax");
	   doit("DOCPROPERTY", data, "$  3.89 is the sales tax");
	} 
	 
	@Test
	public void testNumber69() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# \"$##0.00 'is the ##.00 goodness'\"", "3.89");
	   doit("MERGEFIELD", data, "$  3.89 is the ##.00 goodness");
	   doit("DOCPROPERTY", data, "$  3.89 is the ##.00 goodness");
	} 
	 
	@Test
	public void testNumber70() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# \"$##0.00 is the '##.00' goodness\"", "3.89");
	   doit("MERGEFIELD", data, "$  3.89 is the ##.00 goodness");
	   doit("DOCPROPERTY", data, "$  3.89 is the ##.00 goodness");
	} 
	 
	 
	@Test
	public void testNumber72() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# 00", "€180,000.00 EUR");
	   doit("MERGEFIELD", data, "180000");
	   doit("DOCPROPERTY", data, "180000");
	} 
	
	@Test
	public void testNumber42() throws TransformerException, Docx4JException {
		SwitchTestData data = new SwitchTestData("\\# x#.#x", "123456");
		try {
			doit("MERGEFIELD", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
		try {
			doit("DOCPROPERTY", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
	}
	 
	@Test
	public void testNumber43() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# x#.#x", "123.456");
		try {
			doit("MERGEFIELD", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
		try {
			doit("DOCPROPERTY", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
	} 
	@Test
	public void testNumber49() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# .###x", "-0.75");
		try {
			doit("MERGEFIELD", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
		try {
			doit("DOCPROPERTY", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
	} 
	 
	@Test
	public void testNumber50() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# .###x", "-.75");
		try {
			doit("MERGEFIELD", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
		try {
			doit("DOCPROPERTY", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
	} 
	 
	@Test
	public void testNumber51() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# .###", "-0.75");
		try {
			doit("MERGEFIELD", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
		try {
			doit("DOCPROPERTY", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
	} 
	 
	@Test
	public void testNumber52() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# .###", "-.75");
		try {
			doit("MERGEFIELD", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
		try {
			doit("DOCPROPERTY", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
	} 
	 
	@Test
	public void testNumber53() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# .000", "-0.75");
		try {
			doit("MERGEFIELD", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
		try {
			doit("DOCPROPERTY", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
	} 
	 
	@Test
	public void testNumber54() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# .000", "-.75");
		try {
			doit("MERGEFIELD", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
		try {
			doit("DOCPROPERTY", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
	} 
	
	@Test
	public void testNumber58() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# .00", "95.4");
		try {
			doit("MERGEFIELD", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
		try {
			doit("DOCPROPERTY", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
	} 
	 
	@Test
	public void testNumber59() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# .##", "95.4");
		try {
			doit("MERGEFIELD", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
		try {
			doit("DOCPROPERTY", data, "class org.docx4j.model.fields.FieldFormattingException");
		} catch (Exception e) {
			System.out.println("[" + data.toString() + "] " + e.getMessage());
			assertTrue(FieldFormattingException.class.isAssignableFrom(e.getClass()));
		}
	} 
	
	@Test
	public void testNumber66() throws TransformerException, Docx4JException {
	   // a literal among the places, written at its place (Word, rounds cr089-at2 and cr089-at3; before 17.3.8 refused)
	   SwitchTestData data = new SwitchTestData("\\# #%#", "33");
	   doit("MERGEFIELD", data, "3%3");
	   doit("DOCPROPERTY", data, "3%3");
	} 
	 
	@Test
	public void testNumber67() throws TransformerException, Docx4JException {
	   // a literal among the places, written at its place (Word, rounds cr089-at2 and cr089-at3; before 17.3.8 refused)
	   SwitchTestData data = new SwitchTestData("\\# #$#", "33");
	   doit("MERGEFIELD", data, "3$3");
	   doit("DOCPROPERTY", data, "3$3");
	} 
	
	@Test
	public void testNumber71() throws TransformerException, Docx4JException {
	   // a literal among the places, written at its place (Word, rounds cr089-at2 and cr089-at3; before 17.3.8 refused)
	   SwitchTestData data = new SwitchTestData("\\# #'y'#", "34");
	   doit("MERGEFIELD", data, "3y4");
	   doit("DOCPROPERTY", data, "3y4");
	} 
	
	@Test
	public void testNumber73() throws TransformerException, Docx4JException {
	   Docx4jProperties.setProperty("docx4j.Fields.Numbers.JavaStylePercentHandling", true);
	   SwitchTestData data = new SwitchTestData("\\# ##%", "33");
	   doit("MERGEFIELD", data, "3300%");
	   doit("DOCPROPERTY", data, "3300%");
	   Docx4jProperties.setProperty("docx4j.Fields.Numbers.JavaStylePercentHandling", false);
	} 

	@Test
	public void testNumber74() throws TransformerException, Docx4JException {
	   Docx4jProperties.setProperty("docx4j.Fields.Numbers.JavaStylePercentHandling", true);
	   SwitchTestData data = new SwitchTestData("\\# ##%", ".33");
	   doit("MERGEFIELD", data, "33%");
	   doit("DOCPROPERTY", data, "33%");
	   Docx4jProperties.setProperty("docx4j.Fields.Numbers.JavaStylePercentHandling", false);
	} 

	@Test
	public void testNumber75() throws TransformerException, Docx4JException {
	   Docx4jProperties.setProperty("docx4j.Fields.Numbers.JavaStylePercentHandling", true);
	   SwitchTestData data = new SwitchTestData("\\# ##%", "0.33");
	   doit("MERGEFIELD", data, "33%");
	   doit("DOCPROPERTY", data, "33%");
	   Docx4jProperties.setProperty("docx4j.Fields.Numbers.JavaStylePercentHandling", false);
	} 

	@Test
	public void testNumber76() throws TransformerException, Docx4JException {
	   Docx4jProperties.setProperty("docx4j.Fields.Numbers.JavaStylePercentHandling", true);
	   SwitchTestData data = new SwitchTestData("\\# ##%", "1.33");
	   doit("MERGEFIELD", data, "133%");
	   doit("DOCPROPERTY", data, "133%");
	   Docx4jProperties.setProperty("docx4j.Fields.Numbers.JavaStylePercentHandling", false);
	} 

	
	// All these should return Error! Switch argument not specified.
	
	@Test
	public void testNumber1() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# ", "AA");
	   doit("MERGEFIELD", data, "Error! Switch argument not specified.");  
	   doit("DOCPROPERTY", data, "Error! Switch argument not specified.");
	} 
	 
	@Test
	public void testNumber2() throws TransformerException, Docx4JException {
	   SwitchTestData data = new SwitchTestData("\\# ", "123.4500");
	   doit("MERGEFIELD", data, "Error! Switch argument not specified.");
	   doit("DOCPROPERTY", data, "Error! Switch argument not specified.");
	} 
//	 
//	@Test
//	public void testNumber3() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "-123.4500");
//	   doit("MERGEFIELD", data, "-123.4500");
//	   doit("DOCPROPERTY", data, "-123.4500");
//	} 
//	 
//	@Test
//	public void testNumber4() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "123");
//	   doit("MERGEFIELD", data, "123");
//	   doit("DOCPROPERTY", data, "123");
//	} 
//	 
//	@Test
//	public void testNumber5() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "-123");
//	   doit("MERGEFIELD", data, "-123");
//	   doit("DOCPROPERTY", data, "-123");
//	} 
//	 
//	@Test
//	public void testNumber6() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "123.");
//	   doit("MERGEFIELD", data, "123");
//	   doit("DOCPROPERTY", data, "123."); // NB result is different
//	} 
//	 
//	@Test
//	public void testNumber7() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "-123.");
//	   doit("MERGEFIELD", data, "-123");
//	   doit("DOCPROPERTY", data, "-123."); // NB result is different
//	} 
//	 
//	@Test
//	public void testNumber8() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "0");
//	   doit("MERGEFIELD", data, "0");
//	   doit("DOCPROPERTY", data, "0");
//	} 
//	 
//	@Test
//	public void testNumber9() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "00");
//	   doit("MERGEFIELD", data, "00");
//	   doit("DOCPROPERTY", data, "00");
//	} 
//	 
//	@Test
//	public void testNumber10() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "0.");
//	   doit("MERGEFIELD", data, "0");
//	   doit("DOCPROPERTY", data, "0.");  // NB result is different
//	} 
//	 
//	@Test
//	public void testNumber11() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "01");
//	   doit("MERGEFIELD", data, "01");
//	   doit("DOCPROPERTY", data, "01");
//	} 
//	 
//	@Test
//	public void testNumber12() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "0.1");
//	   doit("MERGEFIELD", data, "0.1");
//	   doit("DOCPROPERTY", data, "0.1");
//	} 
//	 
//	@Test
//	public void testNumber13() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "0.0");
//	   doit("MERGEFIELD", data, "0.0");
//	   doit("DOCPROPERTY", data, "0.0");
//	} 
//	 
//	@Test
//	public void testNumber14() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "0.00");
//	   doit("MERGEFIELD", data, "0.00");
//	   doit("DOCPROPERTY", data, "0.00");
//	} 
//	 
//	@Test
//	public void testNumber15() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "0.00 0");
//	   doit("MERGEFIELD", data, "0.00 0");
//	   doit("DOCPROPERTY", data, "0.00 0");
//	} 
//	 
//	@Test
//	public void testNumber16() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "0.00 1");
//	   doit("MERGEFIELD", data, "0.00 1");
//	   doit("DOCPROPERTY", data, "0.00 1");
//	} 
//	 
//	@Test
//	public void testNumber17() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "0.00 A");
//	   doit("MERGEFIELD", data, "0.00 A");
//	   doit("DOCPROPERTY", data, "0.00 A");
//	} 
//	 
//	@Test
//	public void testNumber18() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "0.00 W");
//	   doit("MERGEFIELD", data, "0.00 W");
//	   doit("DOCPROPERTY", data, "0.00 W");
//	} 
//	 
//	@Test
//	public void testNumber19() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "\"01\"");
//	   doit("MERGEFIELD", data, "01");
//	   doit("DOCPROPERTY", data, "01");
//	} 
//	 
//	@Test
//	public void testNumber20() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "\"0.1\"");
//	   doit("MERGEFIELD", data, "0.1");
//	   doit("DOCPROPERTY", data, "0.1");
//	} 
//	 
//	@Test
//	public void testNumber21() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "\"0.0\"");
//	   doit("MERGEFIELD", data, "0.0");
//	   doit("DOCPROPERTY", data, "0.0");
//	} 
//	 
//	@Test
//	public void testNumber22() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "\"0.00\"");
//	   doit("MERGEFIELD", data, "0.00");
//	   doit("DOCPROPERTY", data, "0.00");
//	} 
//	 
//	@Test
//	public void testNumber23() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "\"0.00 0\"");
//	   doit("MERGEFIELD", data, "0.00 0");
//	   doit("DOCPROPERTY", data, "0.00 0");
//	} 
//	 
//	@Test
//	public void testNumber24() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "\"0.00 1\"");
//	   doit("MERGEFIELD", data, "0.00 1");
//	   doit("DOCPROPERTY", data, "0.00 1");
//	} 
//	 
//	@Test
//	public void testNumber25() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "\"0.00 A\"");
//	   doit("MERGEFIELD", data, "0.00 A");
//	   doit("DOCPROPERTY", data, "0.00 A");
//	} 
//	 
//	@Test
//	public void testNumber26() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "\"0.00 W\"");
//	   doit("MERGEFIELD", data, "0.00 W");
//	   doit("DOCPROPERTY", data, "0.00 W");
//	} 
//	 
//	@Test
//	public void testNumber27() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "0000123456");
//	   doit("MERGEFIELD", data, "0000123456");
//	   doit("DOCPROPERTY", data, "0000123456");
//	} 
//	 
//	@Test
//	public void testNumber28() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "000012345.006");
//	   doit("MERGEFIELD", data, "000012345.006");
//	   doit("DOCPROPERTY", data, "000012345.006");
//	} 
//	 
//	@Test
//	public void testNumber29() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "0000123AA456");
//	   doit("MERGEFIELD", data, "0000123AA456");
//	   doit("DOCPROPERTY", data, "0000123AA456");
//	} 
//	 
//	@Test
//	public void testNumber30() throws TransformerException, Docx4JException {
//	   SwitchTestData data = new SwitchTestData("\\# ", "0000123AA45.006");
//	   doit("MERGEFIELD", data, "0000123AA45.006");
//	   doit("DOCPROPERTY", data, "0000123AA45.006");
//	} 
	 
	
	
	/** AQ (CR-089 round 6; Word round cr089-p9, q00 to q03, the fields updated on open; CR-089's U18): a picture's
	 *  sections, positive;negative[;zero].  The negative section formats the magnitude, its own literals showing the
	 *  sign; zero takes the positive section where there is no third; an empty third section, or '', is empty text.
	 *  docx4j read no sections before 17.3.8 and refused each at the negative's '('. */
	@Test
	public void sections() throws Docx4JException, TransformerException {
		String[][] cases = {
				// q00
				{"$#,##0.00;($#,##0.00)", "1234.5", "$1,234.50"},
				{"$#,##0.00;($#,##0.00)", "-1234.5", "($1,234.50)"},
				{"$#,##0.00;($#,##0.00)", "0", "$   0.00"},
				// q01
				{"$#,##0.00;($#,##0.00);''", "1234.5", "$1,234.50"},
				{"$#,##0.00;($#,##0.00);''", "-1234.5", "($1,234.50)"},
				{"$#,##0.00;($#,##0.00);''", "0", ""},
				// q02: five sections, the third empty
				{"$#,##0.00;($#,##0.00);;;''", "1234.5", "$1,234.50"},
				{"$#,##0.00;($#,##0.00);;;''", "-1234.5", "($1,234.50)"},
				{"$#,##0.00;($#,##0.00);;;''", "0", ""},
				// a ; in a literal is no section
				{"0.0' a;b'", "2", "2.0 a;b"},
		};
		for (String[] c : cases) {
			doit("MERGEFIELD", new SwitchTestData("\\# \"" + c[0] + "\"", c[1]), c[2]);
		}
	}

	/** AQ2 (Word round cr089-p9, q03): with no sections, the sign before the first digit, each 0 before the point a
	 *  digit, each # with no digit a space, the comma dropped with the spaces.  docx4j gave -$1,234.50 and $.00 (it made
	 *  every place before the point the first one's kind). */
	@Test
	public void signAndZeroWithNoSections() throws Docx4JException, TransformerException {
		String[][] cases = {
				{"$#,##0.00", "1234.5", "$1,234.50"},
				{"$#,##0.00", "-1234.5", "$-1,234.50"},
				{"$#,##0.00", "0", "$   0.00"},
				// CR-067's merge probe, M08
				{"$#,##0.00", "150", "$ 150.00"},
				{"#,##0", "1234567", "1,234,567"},
				{"0,000", "5", "0,005"},
				// a comma before the places: grouping, which DecimalFormat read as groups of one (1,2,3,4.50)
				{",0.00", "1234.5", "1,234.50"},
		};
		for (String[] c : cases) {
			doit("MERGEFIELD", new SwitchTestData("\\# \"" + c[0] + "\"", c[1]), c[2]);
		}
	}

	// ---------------------------------------------------------------------------------------
	
	private void doit(String fieldname, SwitchTestData triple, String expectedResult)  throws TransformerException, Docx4JException {
		
		String instr = fieldname + " foo " + triple.format;
		String result = getFormat(instr, triple.val);
		assertEquals(triple.toString(), expectedResult, result);
	}
	
	private String getFormat(String instr, String val) throws TransformerException, Docx4JException {
			
		FldSimpleModel fsm = new FldSimpleModel();
		fsm.build(instr);
		return FormattingSwitchHelper.applyFormattingSwitch(null, fsm, val);		
	}
		
	private static class SwitchTestData {

		String format;
		String val;
		
		public String toString() {
			return "format " + format + " to data " + val;
		}

		public SwitchTestData(String format, String val) {

			this.format = format;
			this.val = val;
		}
	}
	
	
	/**
	 * What Word makes of a text which isn't a plain number (docx4j's round hash-w1, where QUOTE, REF and DOCPROPERTY agree;
	 * MERGEFIELD's is inferred from them): a text with no number, an empty one among them, is left as it is.
	 * But 2027-12-08 is 2007 in Word, and a date is left alone here.
	 */
	@Test
	public void testPictureOfAnyTextAsWord() throws Exception {
		String[] pictures = { "0.0", "#,##0.00", "$#,##0.00;($#,##0.00);zero", "0%" };
		// the text, and its result by each picture; the text alone where every picture leaves it
		String[][] cases = {
				{ "" }, { " " }, { "hello" }, { "N/A" }, { "-" }, { "TBC" }, { "$14.55", "14.6", "  14.55", "$  14.55", "15%" },
				{ "$1,234.50", "1234.5", "1,234.50", "$1,234.50", "1235%" }, { "1,234.5", "1234.5", "1,234.50", "$1,234.50", "1235%" },
				{ "\u00A31,000", "1000.0", "1,000.00", "$1,000.00", "1000%" }, { "\u20AC14.55", "14.6", "  14.55", "$  14.55", "15%" },
				{ "USD 14.55", "14.6", "  14.55", "$  14.55", "15%" }, { "14.55 USD", "14.6", "  14.55", "$  14.55", "15%" }, { "$-5" },
				{ "-$5", "-5.0", "-   5.00", "($   5.00)", "-5%" }, { "($5)", "-5.0", "-   5.00", "($   5.00)", "-5%" },
				{ "-5", "-5.0", "-   5.00", "($   5.00)", "-5%" }, { "(5)", "-5.0", "-   5.00", "($   5.00)", "-5%" },
				{ "0", "0.0", "   0.00", "zero", "0%" }, { "0.5", "0.5", "   0.50", "$   0.50", "1%" },
				{ ".5", "0.5", "   0.50", "$   0.50", "1%" }, { "12 dogs", "12.0", "  12.00", "$  12.00", "12%" },
				{ "dogs 12", "12.0", "  12.00", "$  12.00", "12%" }, { "3 and 4", "7.0", "   7.00", "$   7.00", "7%" },
				{ "$5 - $3", "2.0", "   2.00", "$   2.00", "2%" }, { "1/0" }, { "2 * (3 + 4)", "14.0", "  14.00", "$  14.00", "14%" },
				{ "12 * 1,5" }, { "5 -" }, { "50%", "0.5", "   0.50", "$   0.50", "1%" }, { "1,5", "6.0", "   6.00", "$   6.00", "6%" },
				{ "1 234", "235.0", " 235.00", "$ 235.00", "235%" }, { "10:30", "40.0", "  40.00", "$  40.00", "40%" },
				{ "2027-12-08" }, { "1e3" },
				{ "555-1234", "-679.0", "- 679.00", "($ 679.00)", "-679%" }, { "Flat 3, 12 High St", "15.0", "  15.00", "$  15.00", "15%" } };
		for (String[] c : cases) {
			for (int i = 0; i < pictures.length; i++) {
				for (String field : new String[] { "QUOTE", "REF", "DOCPROPERTY", "MERGEFIELD" }) {
					FieldInstruction instruction = FieldInstruction.parse(field + " x \\# \"" + pictures[i] + "\"");
					assertEquals(field + " " + pictures[i] + " of " + c[0], c.length == 1 ? c[0] : c[i + 1],
							FormattingSwitchHelper.applyFormattingSwitch(null, instruction, c[0]));
				}
			}
		}
		assertEquals("a later switch has the text", "HELLO",
				FormattingSwitchHelper.applyFormattingSwitch(null, FieldInstruction.parse("MERGEFIELD x \\# \"0.0\" \\* Upper"), "hello"));
	}

}
