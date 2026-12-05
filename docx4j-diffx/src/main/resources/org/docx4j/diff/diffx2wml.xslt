<?xml version="1.0" encoding="UTF-8" ?>
<xsl:stylesheet xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
  	xmlns:dfx="http://www.topologi.com/2005/Diff-X"
    xmlns:del="http://www.topologi.com/2005/Diff-X/Delete"
    xmlns:ins="http://www.topologi.com/2005/Diff-X"
    xmlns:pkg="http://schemas.microsoft.com/office/2006/xmlPackage"
    xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    xmlns:mc="http://schemas.openxmlformats.org/markup-compatibility/2006"
 	xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"    
    xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
    xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"
	xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"    
	xmlns:w14="http://schemas.microsoft.com/office/word/2010/wordml"
	xmlns:m="http://schemas.openxmlformats.org/officeDocument/2006/math"
	xmlns:v="urn:schemas-microsoft-com:vml"
	xmlns:o="urn:schemas-microsoft-com:office:office"
	xmlns:java="http://xml.apache.org/xalan/java"    
  xmlns:xml="http://www.w3.org/XML/1998/namespace"
  xmlns:xalan="http://xml.apache.org/xalan"
                
  version="1.0" 
        exclude-result-prefixes="java w14 m v o">	
  

  <!-- 
  *  Copyright 2007, Plutext Pty Ltd.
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
  -->

  <xsl:output method="xml" encoding="utf-8" omit-xml-declaration="no" 
  indent="yes" xalan:indent-amount="4" />  
  
<xsl:param name="Differencer"/>  
<xsl:param name="author"/>
<xsl:param name="date"/>
	<!--  NB: do not set date to an empty string,
		  or 
		  
java.lang.IllegalArgumentException: 
	at com.sun.org.apache.xerces.internal.jaxp.datatype.XMLGregorianCalendarImpl$Parser.parseAndSetYear(XMLGregorianCalendarImpl.java:2850)
	at com.sun.org.apache.xerces.internal.jaxp.datatype.XMLGregorianCalendarImpl$Parser.parse(XMLGregorianCalendarImpl.java:2737)
	at com.sun.org.apache.xerces.internal.jaxp.datatype.XMLGregorianCalendarImpl.<init>(XMLGregorianCalendarImpl.java:433)
	at com.sun.org.apache.xerces.internal.jaxp.datatype.DatatypeFactoryImpl.newXMLGregorianCalendar(DatatypeFactoryImpl.java:230)
	at com.sun.xml.bind.v2.model.impl.RuntimeBuiltinLeafInfoImpl$13.parse(RuntimeBuiltinLeafInfoImpl.java:546)		  
		  
		   -->
		   
<xsl:param name="docPartRelsLeft"/>
<xsl:param name="docPartRelsRight"/>
<xsl:param name="relsDiffIdentifier"/>
<!-- 'true' (Word for Mac): where this stylesheet itself writes an older and a newer form of one thing, the newer,
     inserted, comes first.  'false' (the default; Word for Windows): the older, deleted, first. -->
<xsl:param name="insertionFirst" select="'false'"/>
		   

<xsl:preserve-space elements="ins del w:t"/> 

  <xsl:template match="/ | @*|node()">
    <xsl:choose>
        <xsl:when test="parent::w:r"> <!--  handle eg w:br -->
            <w:r>
                <xsl:copy>
                  <xsl:apply-templates select="@*|node()"/>
                </xsl:copy>
            </w:r>
        </xsl:when>
        <xsl:otherwise>
            <xsl:copy>
              <xsl:apply-templates select="@*|node()"/>
            </xsl:copy>
        </xsl:otherwise>
    </xsl:choose>
  </xsl:template>


  <!-- An attribute diffx gives in its del: namespace is the older document's (an element deleted, or an attribute of
       one it matched whose value changed): left out here, where what is written is the newer document's.  Until 17.3.8
       del:val became w:val, the older value on the newer's element.  (A deleted element's own: deleted-attributes.) -->
  <xsl:template match="@del:*"/>

  <!-- diffx's markers of an inserted attribute (its Insert namespace, ins:val="true" ..) go, in every mode that copies
       attributes: JAXB ignores them on what it binds, but an element it keeps as DOM (a w:object's w:objectEmbed) kept
       them, attributes the schema doesn't allow.  Since 17.3.8. -->
  <xsl:template match="@*[namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert']"/>
  <xsl:template match="@*[namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert']" mode="inserted-table"/>
  <xsl:template match="@*[namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert']" mode="deleted-table"/>

<!-- 
  <xsl:template match="*[@dfx:insert='true']" >
    <xsl:copy>
      <xsl:apply-templates select="@*|node()"/>
    </xsl:copy>
    
  </xsl:template>
 -->
   
  
  <!--  
  
  	In the case of <w:p dfx:delete="true">, 
  	there are 3 distinct cases we need to handle:
  	
  	The first is simple.  It occurs when a paragraph has been
  	deleted.  For that we want to end up with:
  	
  		<w:p>
  			<w:pPr>
  				<w:rPr><w:del ...> <~~~~~~~
  				
  			<w:r><w:delText>....
  			
  	The second is more complex.  It occurs
  	when diffing two paragraphs results in:
  	
  		<w:p dfx:insert="true">
  			<w:p dfx:delete="true">
  			 
  
    The third is the converse of the second.
    I haven't seen it in a real document, but ...
    
  
  -->
  <xsl:template match="w:p[@dfx:delete and not(parent::w:p)]">
  	<!--  We need a paragraph in the document, 
  	      to contain the deleted content. -->
  	<xsl:comment>Handling simple deleted w:p</xsl:comment>
  	<w:p>
    	<xsl:apply-templates/>
    </w:p>
  </xsl:template>

  <!-- A paragraph deleted whole has its mark deleted, and one inserted whole its mark inserted, as Word marks them
       (w:del or w:ins first in its w:pPr/w:rPr); a deleted one keeps its own properties (its style, its numbering ..),
       which diffx gives in its del: namespace.  Until 17.3.8 neither mark was marked: accepting the changes left each
       deleted paragraph in place, empty, and rejecting them each inserted one; and a deleted paragraph's properties
       were dropped.  A paragraph holding content of the other document (one diffx aligned into it) keeps its mark
       unmarked, as a row does. -->
  <xsl:template match="w:p[@dfx:delete and not(parent::w:p)][not(descendant::*[@dfx:insert] or descendant::dfx:ins or descendant::ins)]" priority="2">
  	<w:p>
  	  <xsl:call-template name="paragraph-properties">
  	    <xsl:with-param name="revision" select="'del'"/>
  	  </xsl:call-template>
  	  <xsl:apply-templates select="node()[not(self::w:pPr)]"/>
  	</w:p>
  </xsl:template>

  <xsl:template match="w:p[@dfx:insert and not(parent::w:p)][not(descendant::*[@dfx:delete] or descendant::dfx:del or descendant::del)]" priority="2">
  	<w:p>
  	  <xsl:apply-templates select="@*"/>
  	  <xsl:call-template name="paragraph-properties">
  	    <xsl:with-param name="revision" select="'ins'"/>
  	  </xsl:call-template>
  	  <xsl:apply-templates select="node()[not(self::w:pPr)]"/>
  	</w:p>
  </xsl:template>

  <!-- A paragraph in both documents by its content, whose mark is in one only (CR-096 phase 4; Docx4jDriver's
       lastMark gives it dfx:mark): its mark inserted or deleted, its content as it is diffed.  Paragraphs added
       after a container's last one, or deleted there, are written so: the mark which ends a body or a cell can be
       neither inserted nor deleted, so the mark inserted is that of the paragraph the new ones follow, and the last
       new paragraph has the mark that one had (as Word marks paragraphs typed at a document's end).  Its properties
       are those of the document its mark is in, which the driver writes unmarked. -->
  <xsl:template match="w:p[@dfx:mark]" priority="4">
  	<w:p>
  	  <xsl:apply-templates select="@*[not(namespace-uri()='http://www.topologi.com/2005/Diff-X')]"/>
  	  <w:pPr>
  	    <xsl:apply-templates select="w:pPr/*[not(self::w:rPr or self::w:sectPr or self::w:pPrChange)]"/>
  	    <w:rPr>
  	      <xsl:choose>
  	        <xsl:when test="@dfx:mark='del'">
  	          <w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}"/>
  	        </xsl:when>
  	        <xsl:otherwise>
  	          <w:ins w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}"/>
  	        </xsl:otherwise>
  	      </xsl:choose>
  	      <xsl:apply-templates select="w:pPr/w:rPr/*[not(self::w:ins or self::w:del or self::w:moveFrom or self::w:moveTo)]"/>
  	    </w:rPr>
  	    <xsl:apply-templates select="w:pPr/w:sectPr"/>
  	  </w:pPr>
  	  <xsl:apply-templates select="node()[not(self::w:pPr)]"/>
  	</w:p>
  </xsl:template>

  <!-- A block-level content control inserted or deleted whole, in Word's form for one inserted or deleted under
       tracking: w:customXmlInsRangeStart (or Del), the control, whose content starts with that marker's end and ends
       with a second start, and that second start's end.  So rejecting the changes takes an inserted control away, and
       accepting them a deleted one (docx4j-core, as Word); with only its paragraphs marked, an inserted control stayed,
       emptied, and a deleted one lost its element (its paragraphs were written without it).  A control holding content
       of the other document (one diffx aligned into it) is left as it was. -->
  <xsl:template match="w:sdt[@dfx:insert][w:sdtContent][parent::w:body or parent::w:tc or parent::w:sdtContent]
      [not(descendant::*[@dfx:delete] or descendant::dfx:del or descendant::del)]" priority="3">
    <xsl:variable name="a" select="java:org.docx4j.diff.Differencer.getId()"/>
    <xsl:variable name="b" select="java:org.docx4j.diff.Differencer.getId()"/>
    <w:customXmlInsRangeStart w:id="{$a}" w:author="{$author}" w:date="{$date}"/>
    <w:sdt>
      <xsl:apply-templates select="*[not(self::w:sdtContent)]"/>
      <w:sdtContent>
        <w:customXmlInsRangeEnd w:id="{$a}"/>
        <xsl:apply-templates select="w:sdtContent/node()"/>
        <w:customXmlInsRangeStart w:id="{$b}" w:author="{$author}" w:date="{$date}"/>
      </w:sdtContent>
    </w:sdt>
    <w:customXmlInsRangeEnd w:id="{$b}"/>
  </xsl:template>
  <xsl:template match="w:sdt[@dfx:delete][w:sdtContent][parent::w:body or parent::w:tc or parent::w:sdtContent]
      [not(descendant::*[@dfx:insert] or descendant::dfx:ins or descendant::ins)]" priority="3">
    <xsl:variable name="a" select="java:org.docx4j.diff.Differencer.getId()"/>
    <xsl:variable name="b" select="java:org.docx4j.diff.Differencer.getId()"/>
    <w:customXmlDelRangeStart w:id="{$a}" w:author="{$author}" w:date="{$date}"/>
    <w:sdt>
      <xsl:apply-templates select="*[not(self::w:sdtContent)]" mode="deleted-copy"/>
      <w:sdtContent>
        <w:customXmlDelRangeEnd w:id="{$a}"/>
        <xsl:apply-templates select="w:sdtContent/node()"/>
        <w:customXmlDelRangeStart w:id="{$b}" w:author="{$author}" w:date="{$date}"/>
      </w:sdtContent>
    </w:sdt>
    <w:customXmlDelRangeEnd w:id="{$b}"/>
  </xsl:template>

  <!-- the driver's marker never reaches the redline -->
  <xsl:template match="@dfx:mark"/>
  <xsl:template match="@dfx:mark" mode="inserted-table"/>
  <xsl:template match="@dfx:mark" mode="deleted-table"/>

  <!-- The last paragraph of a cell deleted or inserted as a cell (w:cellDel, w:cellIns) keeps its mark unmarked, as
       Word's compare leaves it (CR-096 section 3.3): its text is marked, and the cell's own mark says the rest. -->
  <xsl:template match="w:tr[not(@dfx:delete or @dfx:insert)]/w:tc[@dfx:delete]/w:p[@dfx:delete][not(following-sibling::*)][not(descendant::*[@dfx:insert] or descendant::dfx:ins or descendant::ins)]" priority="3">
  	<w:p>
  	  <xsl:call-template name="paragraph-properties">
  	    <xsl:with-param name="revision" select="'del'"/>
  	    <xsl:with-param name="marked" select="false()"/>
  	  </xsl:call-template>
  	  <xsl:apply-templates select="node()[not(self::w:pPr)]"/>
  	</w:p>
  </xsl:template>
  <xsl:template match="w:tr[not(@dfx:delete or @dfx:insert)]/w:tc[@dfx:insert]/w:p[@dfx:insert][not(following-sibling::*)][not(descendant::*[@dfx:delete] or descendant::dfx:del or descendant::del)]" priority="3">
  	<w:p>
  	  <xsl:apply-templates select="@*"/>
  	  <xsl:call-template name="paragraph-properties">
  	    <xsl:with-param name="revision" select="'ins'"/>
  	    <xsl:with-param name="marked" select="false()"/>
  	  </xsl:call-template>
  	  <xsl:apply-templates select="node()[not(self::w:pPr)]"/>
  	</w:p>
  </xsl:template>

  <!-- the paragraph's w:pPr, its mark's revision first in its w:rPr (the elements before w:rPr, w:rPr, then its
       w:sectPr; a deleted paragraph's w:sectPr is left out, as it was) -->
  <xsl:template name="paragraph-properties">
  	<xsl:param name="revision"/>
  	<xsl:param name="marked" select="true()"/> <!-- false: the properties alone, the mark not marked -->
  	<w:pPr>
  	  <xsl:choose>
  	    <xsl:when test="$revision='del'">
  	      <xsl:apply-templates select="w:pPr/*[not(self::w:rPr or self::w:sectPr or self::w:pPrChange)]" mode="deleted-copy"/>
  	      <w:rPr>
  	        <xsl:if test="$marked">
  	          <w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}"/>
  	        </xsl:if>
  	        <xsl:apply-templates select="w:pPr/w:rPr/*[not(self::w:ins or self::w:del or self::w:moveFrom or self::w:moveTo)]" mode="deleted-copy"/>
  	      </w:rPr>
  	    </xsl:when>
  	    <xsl:otherwise>
  	      <xsl:apply-templates select="w:pPr/*[not(self::w:rPr or self::w:sectPr or self::w:pPrChange)]"/>
  	      <w:rPr>
  	        <xsl:if test="$marked">
  	          <w:ins w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}"/>
  	        </xsl:if>
  	        <xsl:apply-templates select="w:pPr/w:rPr/*[not(self::w:ins or self::w:del or self::w:moveFrom or self::w:moveTo)]"/>
  	      </w:rPr>
  	      <xsl:apply-templates select="w:pPr/w:sectPr"/>
  	    </xsl:otherwise>
  	  </xsl:choose>
  	</w:pPr>
  </xsl:template>

  <!-- a deleted element copied whole, its attributes back in its own namespace -->
  <xsl:template match="*" mode="deleted-copy">
  	<xsl:copy>
  	  <xsl:apply-templates select="@*" mode="deleted-attributes"/>
  	  <xsl:apply-templates select="node()" mode="deleted-copy"/>
  	</xsl:copy>
  </xsl:template>
  <xsl:template match="text()" mode="deleted-copy"><xsl:copy/></xsl:template>
  
  <xsl:template match="w:p[@dfx:delete and parent::w:p]">
    <!-- Drop this element, since there is a suitable
    	 parent p in the document to contain the
    	 content; 
    	 retain children
         unless they to have the dfx:delete attribute -->
  	<xsl:comment>Handling diffx nested w:p</xsl:comment>
    <xsl:apply-templates/>
  </xsl:template>
  
  <!--  Just in case? -->
  <xsl:template match="w:p[@dfx:insert and parent::w:p]">
    <!-- Drop this element, since there is a suitable
    	 parent p in the document to contain the
    	 content -->
  	<xsl:comment>Handling diffx nested w:p case3</xsl:comment>
    <xsl:apply-templates/>
  </xsl:template>

  
  <xsl:template match="@dfx:insert" />
  
  
  <!-- A deleted mc:AlternateContent keeps its wrappers, so that each branch's deleted
       paragraphs stay in their branch and the text shows once, not once per branch
       (CR-051 section 10.3, item 11). -->
  <xsl:template match="mc:AlternateContent[@dfx:delete] | mc:Choice[@dfx:delete] | mc:Fallback[@dfx:delete]" priority="2">
    <xsl:copy>
      <xsl:apply-templates select="@*[not(namespace-uri()='http://www.topologi.com/2005/Diff-X')]|node()"/>
    </xsl:copy>
  </xsl:template>

  <!-- ... less a Fallback holding a VML picture (w:pict, w:object), where there is a Choice.  diffx gives a deleted
       element's attributes in its del: namespace, their own (o:allowincell, w10:wrap's type ..) lost, and a deleted
       element not otherwise handled is dropped and its children kept, so the picture's wrappers went and its text
       box's paragraphs stood in the Fallback, inside the paragraph: Word refused it (neurotic_docx_bench,
       a21c45464c).  Word draws the Choice, which keeps the deleted shape, and markup compatibility lets a Fallback
       be absent.  (A deleted AlternateContent whose branches hold paragraphs, CR-051's, keeps both.) -->
  <xsl:template match="mc:Fallback[@dfx:delete][../mc:Choice][descendant::w:pict or descendant::w:object]" priority="3"/>

  <!-- ... with its own attributes, which diffx gives a deleted element in its del: namespace: an mc:Choice's
       Requires is mandatory, and Word refuses a Choice without it.  Until 17.3.8 the @del:* template dropped them. -->
  <xsl:template match="mc:AlternateContent[@dfx:delete]/@del:* | mc:Choice[@dfx:delete]/@del:* | mc:Fallback[@dfx:delete]/@del:*" priority="3">
    <xsl:attribute name="{local-name()}"><xsl:value-of select="."/></xsl:attribute>
  </xsl:template>

  <!-- A w14:paraId or w14:textId at or over 0x80000000, which the specification forbids and Word reports as
       unreadable content, is not carried from an input into the redline (Word gives the paragraph its own). -->
  <xsl:template match="@w14:paraId[string-length(.)=8 and contains('89ABCDEFabcdef', substring(., 1, 1))]
                     | @w14:textId[string-length(.)=8 and contains('89ABCDEFabcdef', substring(., 1, 1))]" priority="6"/>
  <xsl:template match="@w14:paraId[string-length(.)=8 and contains('89ABCDEFabcdef', substring(., 1, 1))]
                     | @w14:textId[string-length(.)=8 and contains('89ABCDEFabcdef', substring(., 1, 1))]" priority="6" mode="deleted-table"/>
  <xsl:template match="@w14:paraId[string-length(.)=8 and contains('89ABCDEFabcdef', substring(., 1, 1))]
                     | @w14:textId[string-length(.)=8 and contains('89ABCDEFabcdef', substring(., 1, 1))]" priority="6" mode="inserted-table"/>

  <xsl:template match="*[@dfx:delete and not(self::w:p)]">
    <!-- Drop this element, but retain its children
         unless they to have the dfx:delete attribute.
         
         A consequence of this is that images will 
         disappear without trace?
         
  		<w:p dfx:delete="true">
  			<w:r dfx:delete="true">
  				<w:rPr dfx:delete="true"><w:noProof dfx:delete="true" /></w:rPr>
  				<w:drawing dfx:delete="true"><wp:inline dfx:delete="true" del:distB="0" del:distL="0" del:distR="0" del:distT="0"><wp:extent dfx:delete="true" del:cx="3143250" del:cy="2286000" /><wp:effectExtent dfx:delete="true" del:b="0" del:l="19050" del:r="0" del:t="0" /><wp:docPr dfx:delete="true" del:descr="http://venturebeat.com/wp-content/uploads/2009/01/imvu.jpg" del:id="2" del:name="Picture 1" /><wp:cNvGraphicFramePr dfx:delete="true"><a:graphicFrameLocks dfx:delete="true" del:noChangeAspect="1" /></wp:cNvGraphicFramePr><a:graphic dfx:delete="true"><a:graphicData dfx:delete="true" del:uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic dfx:delete="true"><pic:nvPicPr dfx:delete="true"><pic:cNvPr dfx:delete="true" del:descr="http://venturebeat.com/wp-content/uploads/2009/01/imvu.jpg" del:id="0" del:name="Picture 1" /><pic:cNvPicPr dfx:delete="true"><a:picLocks dfx:delete="true" del:noChangeArrowheads="1" del:noChangeAspect="1" /></pic:cNvPicPr></pic:nvPicPr><pic:blipFill dfx:delete="true"><a:blip dfx:delete="true" del:link="rId4" /><a:srcRect dfx:delete="true" /><a:stretch dfx:delete="true"><a:fillRect dfx:delete="true" /></a:stretch></pic:blipFill><pic:spPr dfx:delete="true" del:bwMode="auto"><a:xfrm dfx:delete="true"><a:off dfx:delete="true" del:x="0" del:y="0" /><a:ext dfx:delete="true" del:cx="3143250" del:cy="2286000" /></a:xfrm><a:prstGeom dfx:delete="true" del:prst="rect"><a:avLst dfx:delete="true" /></a:prstGeom><a:noFill dfx:delete="true" /><a:ln dfx:delete="true" del:w="9525"><a:noFill dfx:delete="true" /><a:miter dfx:delete="true" del:lim="800000" /><a:headEnd dfx:delete="true" /><a:tailEnd dfx:delete="true" /></a:ln></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing>
  			</w:r>
  		</w:p>
         
         
          -->
    <xsl:apply-templates/>
  </xsl:template>

    

  <!-- A run's properties, as the text written needs them: 'older' (deleted text: the older document's properties,
       a deleted one's attributes back in its own namespace), 'newer' (inserted text: the newer's), or 'tracked' (text
       in both: the newer's, and where they differ from the older's, a w:rPrChange holding the older's, as Word records
       a formatting change, so that rejecting the changes restores them).  Context: the w:r.  Until 17.3.8 deleted
       text had no properties (a deleted w:rPr was left out), a piece of a run's text diffx marked deleted or inserted
       had none (they were looked for on its w:t), and a formatting change was not recorded. -->
  <xsl:template name="run-properties">
    <xsl:param name="which"/>
    <xsl:variable name="rPr" select="w:rPr"/>
    <xsl:choose>
      <xsl:when test="$which='older'">
        <xsl:if test="$rPr[not(@dfx:insert)]">
          <w:rPr><xsl:apply-templates select="$rPr/*[not(@dfx:insert)][not(self::w:rPrChange)]" mode="older-props"/></w:rPr>
        </xsl:if>
      </xsl:when>
      <xsl:otherwise>
        <xsl:variable name="changed" select="$which='tracked' and $rPr[@dfx:insert or @dfx:delete or descendant::*[@dfx:insert or @dfx:delete]
            or descendant-or-self::*/@*[namespace-uri()='http://www.topologi.com/2005/Diff-X/Delete' or namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert']]"/>
        <xsl:if test="$rPr[not(@dfx:delete)] or $changed">
          <w:rPr>
            <xsl:apply-templates select="$rPr[not(@dfx:delete)]/*[not(@dfx:delete)][not(self::w:rPrChange)]" mode="newer-props"/>
            <xsl:if test="$changed">
              <w:rPrChange w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
                <w:rPr><xsl:apply-templates select="$rPr[not(@dfx:insert)]/*[not(@dfx:insert)][not(self::w:rPrChange)]" mode="older-props"/></w:rPr>
              </w:rPrChange>
            </xsl:if>
          </w:rPr>
        </xsl:if>
      </xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <!-- A paragraph in both documents whose properties changed: its properties the newer's, and a w:pPrChange (last in
       its w:pPr) holding the older's, as Word records a paragraph formatting change, so that rejecting the changes
       restores them (its mark's own w:rPr and its w:sectPr aside).  Until 17.3.8 the change was not recorded, and an
       attribute's older value (del:val) was put on the newer's element. -->
  <xsl:template match="w:p[not(@dfx:delete or @dfx:insert)]/w:pPr[@dfx:insert or @dfx:delete
      or descendant::*[not(ancestor-or-self::w:rPr or ancestor-or-self::w:sectPr)][@dfx:insert or @dfx:delete]
      or descendant-or-self::*[not(ancestor-or-self::w:rPr or ancestor-or-self::w:sectPr)]/@*[namespace-uri()='http://www.topologi.com/2005/Diff-X/Delete' or namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert']]" priority="3">
    <w:pPr>
      <xsl:if test="not(@dfx:delete)">
        <xsl:apply-templates select="*[not(@dfx:delete)][not(self::w:pPrChange)]"/>
      </xsl:if>
      <w:pPrChange w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
        <w:pPr>
          <xsl:if test="not(@dfx:insert)">
            <xsl:apply-templates select="*[not(@dfx:insert)][not(self::w:rPr or self::w:sectPr or self::w:pPrChange)]" mode="older-props"/>
          </xsl:if>
        </w:pPr>
      </w:pPrChange>
    </w:pPr>
  </xsl:template>

  <!-- the older document's form of a property: its attributes the older's (del:* back in the element's namespace; an
       attribute diffx marks inserted, ins:x, the newer's, left out), its children the older's -->
  <xsl:template match="*" mode="older-props">
    <xsl:element name="{name()}" namespace="{namespace-uri()}"> <!-- (not xsl:copy: the source's namespace nodes stay behind) -->
      <xsl:for-each select="@*">
        <xsl:variable name="n" select="local-name()"/>
        <xsl:choose>
          <xsl:when test="namespace-uri()='http://www.topologi.com/2005/Diff-X/Delete'">
            <xsl:attribute name="{local-name()}" namespace="{namespace-uri(..)}"><xsl:value-of select="."/></xsl:attribute>
          </xsl:when>
          <xsl:when test="namespace-uri()='http://www.topologi.com/2005/Diff-X' or namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert'"/>
          <xsl:when test="../@*[namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert'][local-name()=$n]"/>
          <xsl:otherwise><xsl:copy/></xsl:otherwise>
        </xsl:choose>
      </xsl:for-each>
      <xsl:apply-templates select="*[not(@dfx:insert)]" mode="older-props"/>
    </xsl:element>
  </xsl:template>

  <!-- the newer document's form: diffx's markers and the older's attributes left out, and its deleted children -->
  <xsl:template match="*" mode="newer-props">
    <xsl:element name="{name()}" namespace="{namespace-uri()}">
      <xsl:copy-of select="@*[not(namespace-uri()='http://www.topologi.com/2005/Diff-X' or namespace-uri()='http://www.topologi.com/2005/Diff-X/Delete'
          or namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert')]"/>
      <xsl:apply-templates select="*[not(@dfx:delete)]" mode="newer-props"/>
    </xsl:element>
  </xsl:template>



  <xsl:template match="w:r">
  
    <xsl:for-each select="*">
    
        <xsl:choose>
            <xsl:when test="self::w:t and count(dfx:del)>0">
                <!-- handle: <w:t>This is sample <dfx:del>doc</dfx:del></w:t>  -->
                <xsl:apply-templates select="." mode="splitText" />
            </xsl:when>
            <xsl:when test="self::w:rPr" />
            <xsl:otherwise>
                <xsl:apply-templates select="." />
            </xsl:otherwise>
        
        </xsl:choose>
    
    </xsl:for-each>

      <!-- NB: 
           <xsl:apply-templates select="w:t|w:tab|w:drawing|w:commentReference|w:sym|w:footnoteReference|w:endnoteReference|w:pPr"/> 
      		1.  note w:pPr (!), that's required because diffX might create
      		
				    <w:r dfx:insert="true">
				      <w:pPr dfx:delete="true">
				        <w:drawing dfx:insert="true">      		
      		
      		2. this XSLT drops run content other than these. What else to keep? -->

  </xsl:template>

  <!-- handle: <w:t>This is sample <dfx:del>doc</dfx:del></w:t>  -->
  <xsl:template match="w:t" mode="splitText">
  
    <xsl:for-each select="node()">
    
        <xsl:choose>
            <xsl:when test="self::dfx:del">
                <xsl:variable name="id" 
                            select="java:org.docx4j.diff.Differencer.getId()" />
                <w:del w:id="{$id}" w:author="{$author}" w:date="{$date}">  <!--  w:date is optional -->
                    <w:r>
                        <xsl:for-each select="ancestor::w:r[1]"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'older'"/></xsl:call-template></xsl:for-each>
                        <w:delText>
                            <xsl:copy-of select="../@xml:space"></xsl:copy-of>
                            <xsl:value-of select="."/>
                        </w:delText>
                    </w:r>
                </w:del>
            
            </xsl:when>
            <xsl:when test="self::dfx:ins">
                <xsl:variable name="id" 
                            select="java:org.docx4j.diff.Differencer.getId()" />
                <w:ins w:id="{$id}" w:author="{$author}" w:date="{$date}">  <!--  w:date is optional -->
                    <w:r>
                        <xsl:for-each select="ancestor::w:r[1]"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'newer'"/></xsl:call-template></xsl:for-each>
                        <w:t>
                            <xsl:copy-of select="../@xml:space"></xsl:copy-of>
                            <xsl:value-of select="."/>
                        </w:t>
                    </w:r>
                </w:ins>
            
            </xsl:when>
            <xsl:otherwise>
                    <w:r>
                        <xsl:for-each select="ancestor::w:r[1]"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'tracked'"/></xsl:call-template></xsl:for-each>
                        <w:t>
                            <xsl:copy-of select="../@xml:space"></xsl:copy-of>
                            <xsl:value-of select="."/>
                        </w:t>
                    </w:r>
            </xsl:otherwise>
        
        </xsl:choose>
    
    </xsl:for-each>
 </xsl:template>

  <xsl:template match="w:t">

       <xsl:apply-templates select="node()"/>

  </xsl:template>
  
  <!-- A w:t in a deletion: its text, each piece a run of w:delText (the text() template below).
       Until 17.3.8 this wrote one w:delText of the w:t's child elements, of which a w:t has none:
       an empty w:delText, outside any run. -->
  <xsl:template match="w:t[ancestor::dfx:del or ancestor::del]">

     <xsl:apply-templates select="node()"/>

  </xsl:template>

	<!-- Text in the document's stories, a text box's among them; not a drawing's own values (wp:align's ..), which
	     stay text.  Until 17.3.8 this was text()[not(ancestor::wp:*)], which also left out a DrawingML text box's
	     paragraphs (they are inside wp:anchor): their text was written straight into the w:p, without its run. -->
	<xsl:template match="text()[not(ancestor::*[self::w:drawing or self::w:txbxContent][1][self::w:drawing])][not(ancestor::m:t)]">

		<xsl:choose>
			<xsl:when test="parent::w:instrText"><xsl:value-of select="." /></xsl:when>
			<xsl:otherwise>
				<w:r>
					<xsl:variable name="which">
						<xsl:choose>
							<xsl:when test="ancestor::dfx:del or ancestor::del">older</xsl:when>
							<xsl:when test="ancestor::dfx:ins or ancestor::ins or ancestor::w:r[1][@dfx:insert]">newer</xsl:when>
							<xsl:otherwise>tracked</xsl:otherwise>
						</xsl:choose>
					</xsl:variable>
					<xsl:for-each select="ancestor::w:r[1]"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="string($which)"/></xsl:call-template></xsl:for-each>
					<xsl:choose>
						<!-- deleted text is w:delText (a w:t in a w:del is an error to Word, which repairs or
						     refuses the file); until 17.3.8 a run deleted whole had its text written as w:t,
						     only a run deleted in part (the splitText mode) as w:delText -->
						<xsl:when test="ancestor::dfx:del or ancestor::del">
							<w:delText xml:space="preserve"><xsl:value-of select="." /></w:delText>
						</xsl:when>
						<xsl:otherwise>
							<w:t xml:space="preserve"><xsl:value-of select="." /></w:t>
						</xsl:otherwise>
					</xsl:choose>
				</w:r>

			</xsl:otherwise>
		</xsl:choose>
    
  </xsl:template>




  <!-- A run's content other than text (a break, a tab, a symbol, a field's characters ..): each in a run of its own,
       with the run's properties, in a w:del where diffx marks it deleted and a w:ins where it marks it inserted, as Word
       marks them; a deleted one's attributes (diffx's del:type, del:fldCharType ..) back in its own namespace.  Until
       17.3.8 a deleted one was dropped (rejecting the changes ran a deleted paragraph's lines together, and left a
       deleted field without its characters) and an inserted one was written unmarked, so that rejecting kept it; a
       tab or a symbol was unmarked either way. -->
  <!-- A note's reference too (CR-096 section 3.13): Word keeps the reference run inside the w:ins or w:del.  Until
       17.3.8 every w:footnoteReference and w:endnoteReference of a changed range was dropped. -->
  <xsl:template match="w:r/w:br | w:r/w:cr | w:r/w:tab | w:r/w:sym | w:r/w:fldChar | w:r/w:noBreakHyphen | w:r/w:softHyphen | w:r/w:ptab
                     | w:r/w:footnoteReference | w:r/w:endnoteReference" priority="4">
    <xsl:choose>
      <xsl:when test="@dfx:delete or parent::w:r[@dfx:delete]">
        <w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
          <w:r>
            <xsl:for-each select="parent::w:r"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'older'"/></xsl:call-template></xsl:for-each>
            <xsl:copy><xsl:apply-templates select="@*" mode="deleted-attributes"/></xsl:copy>
          </w:r>
        </w:del>
      </xsl:when>
      <xsl:when test="@dfx:insert or parent::w:r[@dfx:insert]">
        <w:ins w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
          <w:r>
            <xsl:for-each select="parent::w:r"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'newer'"/></xsl:call-template></xsl:for-each>
            <xsl:copy><xsl:apply-templates select="@*"/></xsl:copy>
          </w:r>
        </w:ins>
      </xsl:when>
      <xsl:otherwise>
        <w:r>
          <xsl:for-each select="parent::w:r"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'tracked'"/></xsl:call-template></xsl:for-each>
          <xsl:copy><xsl:apply-templates select="@*"/></xsl:copy>
        </w:r>
      </xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <!-- A simple field inserted or deleted whole is written as a complex one, as Word writes it (CR-096 section 3.13):
       a begin character, the code (w:delInstrText where deleted), a separate character, the field's result (its own
       runs, marked as any are), an end character, each in a w:ins or w:del.  w:fldSimple can't stand in a w:ins or
       w:del, and marks inside it leave the field itself where it was.  Until 17.3.8 a deleted simple field was
       unwrapped (rejecting gave its result's text back, not the field), and an inserted one kept its w:fldSimple
       unmarked (rejecting left an empty field).  The characters' runs have the properties of the result's first. -->
  <xsl:template match="w:fldSimple[@dfx:delete or @dfx:insert]" priority="4">
    <xsl:variable name="deleted" select="boolean(@dfx:delete)"/>
    <xsl:call-template name="field-character"><xsl:with-param name="type" select="'begin'"/></xsl:call-template>
    <xsl:choose>
      <xsl:when test="$deleted">
        <w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
          <w:r>
            <xsl:for-each select="descendant::w:r[1]"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'older'"/></xsl:call-template></xsl:for-each>
            <w:delInstrText xml:space="preserve"><xsl:value-of select="@del:instr"/></w:delInstrText>
          </w:r>
        </w:del>
      </xsl:when>
      <xsl:otherwise>
        <w:ins w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
          <w:r>
            <xsl:for-each select="descendant::w:r[1]"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'newer'"/></xsl:call-template></xsl:for-each>
            <w:instrText xml:space="preserve"><xsl:value-of select="@w:instr"/></w:instrText>
          </w:r>
        </w:ins>
      </xsl:otherwise>
    </xsl:choose>
    <xsl:call-template name="field-character"><xsl:with-param name="type" select="'separate'"/></xsl:call-template>
    <xsl:apply-templates select="node()"/>
    <xsl:call-template name="field-character"><xsl:with-param name="type" select="'end'"/></xsl:call-template>
  </xsl:template>

  <!-- (context: the w:fldSimple) -->
  <xsl:template name="field-character">
    <xsl:param name="type"/>
    <xsl:choose>
      <xsl:when test="@dfx:delete">
        <w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
          <w:r>
            <xsl:for-each select="descendant::w:r[1]"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'older'"/></xsl:call-template></xsl:for-each>
            <w:fldChar w:fldCharType="{$type}">
              <xsl:if test="$type='begin' and @del:fldLock"><xsl:attribute name="w:fldLock"><xsl:value-of select="@del:fldLock"/></xsl:attribute></xsl:if>
              <xsl:if test="$type='begin' and @del:dirty"><xsl:attribute name="w:dirty"><xsl:value-of select="@del:dirty"/></xsl:attribute></xsl:if>
            </w:fldChar>
          </w:r>
        </w:del>
      </xsl:when>
      <xsl:otherwise>
        <w:ins w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
          <w:r>
            <xsl:for-each select="descendant::w:r[1]"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'newer'"/></xsl:call-template></xsl:for-each>
            <w:fldChar w:fldCharType="{$type}">
              <xsl:if test="$type='begin' and @w:fldLock"><xsl:attribute name="w:fldLock"><xsl:value-of select="@w:fldLock"/></xsl:attribute></xsl:if>
              <xsl:if test="$type='begin' and @w:dirty"><xsl:attribute name="w:dirty"><xsl:value-of select="@w:dirty"/></xsl:attribute></xsl:if>
            </w:fldChar>
          </w:r>
        </w:ins>
      </xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <!-- A VML picture or an object in a run deleted or inserted (a text box, w:pict holding v:textbox; an embedded
       object) stays whole, in a run of its own inside the w:del or w:ins, as Word writes it (CR-096 section 3.13);
       a text box's own paragraphs are marked as the body's are (mark and text).  Until 17.3.8 a deleted one went
       (its wrappers dropped, with its text where only it was deleted), and an inserted w:pict's run was not marked,
       so that rejecting left an empty shape. -->
  <xsl:template match="w:r/w:pict[@dfx:delete or parent::w:r[@dfx:delete]] | w:r/w:object[@dfx:delete or parent::w:r[@dfx:delete]]" priority="6">
    <w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
      <w:r>
        <xsl:for-each select="parent::w:r"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'older'"/></xsl:call-template></xsl:for-each>
        <xsl:apply-templates select="." mode="deleted-vml"/>
      </w:r>
    </w:del>
  </xsl:template>
  <xsl:template match="w:r/w:pict[@dfx:insert or parent::w:r[@dfx:insert]]" priority="5">
    <w:ins w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
      <w:r>
        <xsl:for-each select="parent::w:r"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'newer'"/></xsl:call-template></xsl:for-each>
        <xsl:copy><xsl:apply-templates select="@*|node()"/></xsl:copy>
      </w:r>
    </w:ins>
  </xsl:template>

  <!-- a deleted VML picture's or object's own elements, each with its attributes as they were; a text box's content
       is a story: its paragraphs as the body's deleted ones.  (Whatever diffx aligned into it from the newer
       document is left out: the shape is the older's.) -->
  <xsl:template match="*" mode="deleted-vml">
    <xsl:copy>
      <xsl:apply-templates select="@*" mode="deleted-attributes"/>
      <xsl:apply-templates select="node()[not(self::*[@dfx:insert])]" mode="deleted-vml"/>
    </xsl:copy>
  </xsl:template>
  <xsl:template match="text()" mode="deleted-vml"><xsl:copy/></xsl:template>
  <xsl:template match="dfx:del|del" mode="deleted-vml"><xsl:value-of select="."/></xsl:template>
  <xsl:template match="dfx:ins|ins" mode="deleted-vml"/>
  <xsl:template match="w:txbxContent" mode="deleted-vml">
    <w:txbxContent><xsl:apply-templates select="node()"/></w:txbxContent>
  </xsl:template>

  <!-- A deleted note reference names a note of the older document, which the redline's package doesn't hold: the
       note is copied, its content marked deleted, and the reference given the id the copy has
       (Differencer.composeNote records it; Differencer.addComposedParts puts it into the redline's notes part).
       Where that can't be done (the older document's relationships weren't given), the reference is left out, as
       every note reference was until 17.3.8: one naming a note which isn't there is an error to Word. -->
  <xsl:template match="w:r/w:footnoteReference[@dfx:delete or parent::w:r[@dfx:delete]] | w:r/w:endnoteReference[@dfx:delete or parent::w:r[@dfx:delete]]" priority="5">
    <xsl:variable name="newid" select="string(java:org.docx4j.diff.Differencer.composeNote($Differencer, $docPartRelsRight, $docPartRelsLeft, local-name(), string(@del:id), string($author), string($date)))"/>
    <xsl:if test="$newid!=''">
      <w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
        <w:r>
          <xsl:for-each select="parent::w:r"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'older'"/></xsl:call-template></xsl:for-each>
          <xsl:copy>
            <xsl:apply-templates select="@*[local-name()!='id']" mode="deleted-attributes"/>
            <xsl:attribute name="w:id"><xsl:value-of select="$newid"/></xsl:attribute>
          </xsl:copy>
        </w:r>
      </w:del>
    </xsl:if>
  </xsl:template>

  <!-- An inserted note reference: its note's content is marked inserted too, as Word marks it (the note is
       recorded, Differencer.insertedNote, and marked by Differencer.addComposedParts) -->
  <xsl:template match="w:r/w:footnoteReference[@dfx:insert or parent::w:r[@dfx:insert]] | w:r/w:endnoteReference[@dfx:insert or parent::w:r[@dfx:insert]]" priority="5">
    <xsl:variable name="recorded" select="string(java:org.docx4j.diff.Differencer.insertedNote($Differencer, local-name(), string(@w:id), string($author), string($date)))"/>
    <w:ins w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
      <w:r>
        <xsl:for-each select="parent::w:r"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'newer'"/></xsl:call-template></xsl:for-each>
        <xsl:copy><xsl:apply-templates select="@*"/><xsl:value-of select="$recorded"/></xsl:copy>
      </w:r>
    </w:ins>
  </xsl:template>

  <!-- A field's code, each piece in a run: a piece diffx marks deleted (or of a code deleted whole) w:delInstrText in a
       w:del, one it marks inserted (or of a code inserted whole) w:instrText in a w:ins, the rest w:instrText.  Until
       17.3.8 a deleted code was written as w:delText, text to Word: rejecting the changes showed it. -->
  <xsl:template match="w:r/w:instrText" priority="4">
    <xsl:variable name="deleted" select="boolean(@dfx:delete or parent::w:r[@dfx:delete])"/>
    <xsl:variable name="inserted" select="boolean(@dfx:insert or parent::w:r[@dfx:insert])"/>
    <xsl:for-each select="node()">
      <xsl:choose>
        <xsl:when test="self::dfx:del or self::del or (self::text() and $deleted)">
          <w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
            <w:r>
              <xsl:for-each select="ancestor::w:r[1]"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'older'"/></xsl:call-template></xsl:for-each>
              <w:delInstrText xml:space="preserve"><xsl:value-of select="."/></w:delInstrText>
            </w:r>
          </w:del>
        </xsl:when>
        <xsl:when test="self::dfx:ins or self::ins or (self::text() and $inserted)">
          <w:ins w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
            <w:r>
              <xsl:for-each select="ancestor::w:r[1]"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'newer'"/></xsl:call-template></xsl:for-each>
              <w:instrText xml:space="preserve"><xsl:value-of select="."/></w:instrText>
            </w:r>
          </w:ins>
        </xsl:when>
        <xsl:otherwise>
          <w:r>
            <xsl:for-each select="ancestor::w:r[1]"><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'tracked'"/></xsl:call-template></xsl:for-each>
            <w:instrText xml:space="preserve"><xsl:value-of select="."/></w:instrText>
          </w:r>
        </xsl:otherwise>
      </xsl:choose>
    </xsl:for-each>
  </xsl:template>

  <!-- a deleted element's attributes are in diffx's del: namespace: back in its own (w:val, m:val, w:ascii ..);
       diffx's own markers go.  diffx gives a text element's xml:space as del:space too: back as xml:space there, and
       only there.  (Until 17.3.8 every deleted attribute named space became xml:space: a deleted paragraph's border
       lost its w:space, as a cell's, a table's or a page's border would, and w:cols its w:space.) -->
  <xsl:template match="@del:*" mode="deleted-attributes">
    <xsl:call-template name="deleted-attribute"/>
  </xsl:template>

  <!-- A deleted element's attribute (context: the del: attribute), back as it was.  Its namespace: where the
       element's dfx:ns lists it ("name=namespace", LegacyDiffOutput: an attribute not in its element's namespace),
       that one, or none ("name="): a v:shape's style, an o:OLEObject's ProgID, a c:chart's r:id.  Until 17.3.8 every
       deleted attribute was given its element's namespace (v:style), or none where it was in a drawing (a chart's
       r:id became id), so a deleted VML shape, object, chart or diagram could not be kept.  One in a relationships
       namespace names a relationship of the older document's: it is composed from those, under a new id, as a
       deleted picture's is, so that the part it names (a chart, a diagram's parts, an object's workbook and image)
       comes into the redline's package.  Not listed (text given in diffx's markup, no dfx:ns): the element's
       namespace, or none ($unlisted='none', a drawing's), as before. -->
  <xsl:template name="deleted-attribute">
    <xsl:param name="unlisted" select="'element'"/>
    <xsl:variable name="key" select="concat(' ', local-name(), '=')"/>
    <xsl:variable name="list" select="concat(' ', ../@dfx:ns, ' ')"/>
    <xsl:variable name="local">
      <xsl:choose>
        <xsl:when test="contains(local-name(), '__')"><xsl:value-of select="substring-before(local-name(), '__')"/></xsl:when>
        <xsl:otherwise><xsl:value-of select="local-name()"/></xsl:otherwise>
      </xsl:choose>
    </xsl:variable>
    <xsl:choose>
      <xsl:when test="contains($list, $key)">
        <xsl:variable name="ns" select="substring-before(substring-after($list, $key), ' ')"/>
        <xsl:choose>
          <xsl:when test="$ns=''"><xsl:attribute name="{$local}"><xsl:value-of select="."/></xsl:attribute></xsl:when>
          <xsl:when test="$ns='http://www.w3.org/XML/1998/namespace'"><xsl:attribute name="xml:{$local}"><xsl:value-of select="."/></xsl:attribute></xsl:when>
          <xsl:when test="$ns='http://schemas.openxmlformats.org/officeDocument/2006/relationships' or (local-name()='relid' and parent::v:imagedata)">
            <xsl:choose>
              <xsl:when test="string(.)=''"><xsl:attribute name="{$local}" namespace="{$ns}"/></xsl:when>
              <xsl:otherwise>
                <xsl:variable name="newid" select="concat(string(.), 'R', $relsDiffIdentifier)"/>
                <xsl:variable name="dummy" select="java:org.docx4j.diff.Differencer.registerRelationship($Differencer, $docPartRelsRight, string(.), $newid)"/>
                <xsl:attribute name="{$local}" namespace="{$ns}"><xsl:value-of select="$newid"/></xsl:attribute>
              </xsl:otherwise>
            </xsl:choose>
          </xsl:when>
          <xsl:otherwise><xsl:attribute name="{$local}" namespace="{$ns}"><xsl:value-of select="."/></xsl:attribute></xsl:otherwise>
        </xsl:choose>
      </xsl:when>
      <xsl:when test="$unlisted='none'"><xsl:attribute name="{$local}"><xsl:value-of select="."/></xsl:attribute></xsl:when>
      <xsl:when test="local-name()='space' and (parent::w:t or parent::w:delText or parent::w:instrText or parent::w:delInstrText or parent::m:t)"><xsl:attribute name="xml:space"><xsl:value-of select="."/></xsl:attribute></xsl:when>
      <xsl:otherwise><xsl:attribute name="{$local}" namespace="{namespace-uri(..)}"><xsl:value-of select="."/></xsl:attribute></xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <!-- (the list itself is diffx markup: it goes, in every mode which copies attributes) -->
  <xsl:template match="@dfx:ns" priority="9"/>
  <xsl:template match="@dfx:ns" priority="9" mode="deletedimage"/>
  <xsl:template match="@dfx:ns" priority="9" mode="insertedimage"/>
  <xsl:template match="@dfx:ns" priority="9" mode="deleted-table"/>
  <xsl:template match="@dfx:ns" priority="9" mode="inserted-table"/>
  <xsl:template match="@*[namespace-uri()='http://www.topologi.com/2005/Diff-X' or namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert']" mode="deleted-attributes"/>
  <xsl:template match="@*" mode="deleted-attributes"><xsl:copy/></xsl:template>
  
  <xsl:template match="w:sectPr">
      <xsl:copy>
        <xsl:apply-templates select="@*|node()"/>
      </xsl:copy>
  </xsl:template>
  
  <!-- Drop these.
       If you want them, you'll need to attend to their r:id, using
       java:org.docx4j.diff.Differencer.registerRelationship  
       (see example below) -->
  <xsl:template match="w:headerReference" />
  <xsl:template match="w:footerReference" />

  <!--  w:drawing: there are 3 cases:
  
        (1) drawing deleted (ie present in RHS only)        
        (2) drawing, inserted in LHS
        
        (3) normal drawing, present in LHS & RHS
  
    -->
        
  <!-- A drawing in an object (a strict document's embedded object, w:object holding w:drawing and w:objectEmbed) is
       the object's, not run content: copied as it stands, its run and any revision belonging to the object.  Until
       17.3.8 it was given a w:r (and a w:ins), which w:object doesn't admit. -->
  <xsl:template match="w:object[not(@dfx:delete)]/w:drawing" priority="4">
      <xsl:copy>
        <xsl:apply-templates select="node()"/>
      </xsl:copy>
  </xsl:template>

  <!-- an object inserted whole: the insertion is the run's -->
  <!-- A run's mc:AlternateContent (w:r/mc:AlternateContent: an embedded object, Word's VML in the Choice and strict's
       DrawingML form in the Fallback; a shape, wps in the Choice and VML in the Fallback) is in a run of its own, with
       the run's properties, in a w:ins where diffx inserts it and a w:del where it deletes it; what its branches hold
       (a w:drawing, a w:object) is written bare, the run and its revision being the alternative's.  Until 17.3.8 the
       alternative's run had no properties and its content was given runs of its own (a w:ins and a run, a run inside
       a run), which Word repaired, or with strict01's object refused (bridge rounds ndb-17-w1, ndb-17-w4).  (An
       alternative diffx matched, whose branches' content changed, is written as the newer has it, unmarked.) -->
  <xsl:template match="w:r/mc:AlternateContent" priority="4">
    <xsl:choose>
      <xsl:when test="@dfx:insert">
        <w:ins w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
          <w:r>
            <xsl:for-each select=".."><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'newer'"/></xsl:call-template></xsl:for-each>
            <xsl:copy><xsl:apply-templates select="@*|node()"/></xsl:copy>
          </w:r>
        </w:ins>
      </xsl:when>
      <!-- an embedded object deleted (the Choice Word's VML form, w:object with its shape and OLE object; the
           Fallback strict's drawing): the Choice's object in the deleted run, no alternate content, as Word writes
           it (CR-096 section 3.13), its image and its embedded part composed from the older document's
           relationships.  Until 17.3.8 an empty mc:Choice was written: the object was gone on reject. -->
      <xsl:when test="@dfx:delete and mc:Choice/w:object[@dfx:delete]">
        <w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
          <w:r>
            <xsl:for-each select=".."><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'older'"/></xsl:call-template></xsl:for-each>
            <xsl:apply-templates select="mc:Choice[w:object][1]/w:object[1]" mode="deleted-vml"/>
          </w:r>
        </w:del>
      </xsl:when>
      <xsl:when test="@dfx:delete">
        <w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
          <w:r>
            <xsl:for-each select=".."><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'older'"/></xsl:call-template></xsl:for-each>
            <xsl:copy><xsl:apply-templates select="@*[not(namespace-uri()='http://www.topologi.com/2005/Diff-X')]|node()"/></xsl:copy>
          </w:r>
        </w:del>
      </xsl:when>
      <xsl:otherwise>
        <w:r>
          <xsl:for-each select=".."><xsl:call-template name="run-properties"><xsl:with-param name="which" select="'tracked'"/></xsl:call-template></xsl:for-each>
          <xsl:copy><xsl:apply-templates select="@*|node()"/></xsl:copy>
        </w:r>
      </xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <xsl:template match="w:object[not(@dfx:delete)][parent::mc:Choice or parent::mc:Fallback][ancestor::mc:AlternateContent[1][parent::w:r]]" priority="5">
    <xsl:copy>
      <xsl:apply-templates select="@*|node()"/>
    </xsl:copy>
  </xsl:template>

  <!-- A VML picture's relationship (v:imagedata's r:id or o:relid, v:fill's r:id) is composed from the newer
       document's relationships, as a:blip's is: the caller replaces the newer's image relationships with those
       composed (the CompareDocuments sample's handleRels).  Until 17.3.8 a VML picture kept the newer's id, which
       then named nothing (an embedded object's preview in Word's VML form, a VML shape's fill: neurotic_docx_bench,
       ndb-17-w4). -->
  <xsl:template match="v:imagedata/@r:id | v:imagedata/@o:relid | v:fill/@r:id">
    <xsl:variable name="newid" select="concat(string(.), 'L', $relsDiffIdentifier)"/>
    <xsl:variable name="dummy" select="java:org.docx4j.diff.Differencer.registerRelationship($Differencer, $docPartRelsLeft, string(.), $newid)"/>
    <xsl:attribute name="{name()}" namespace="{namespace-uri()}"><xsl:value-of select="$newid"/></xsl:attribute>
  </xsl:template>

  <xsl:template match="w:object[@dfx:insert]" priority="4">
	<xsl:variable name="id" select="java:org.docx4j.diff.Differencer.getId()" />
    <w:ins w:id="{$id}" w:author="{$author}" w:date="{$date}">
      <w:r>
        <xsl:copy>
          <xsl:apply-templates select="@*|node()"/>
        </xsl:copy>
      </w:r>
    </w:ins>
  </xsl:template>

  <xsl:template match="w:drawing" priority="3">
  
	<xsl:variable name="logdummy" 
		select="java:org.docx4j.diff.Differencer.log('in diffx2wml w:drawing template')" /> 

  	<xsl:choose>
  		<!-- in a run's mc:AlternateContent (w:r/mc:AlternateContent/mc:Choice/w:drawing): the run is the
  		     alternative's, and so is any revision (the w:r/mc:AlternateContent template); until 17.3.8 the drawing was
  		     given a run of its own here, a run inside a run, which Word repaired or refused -->
  		<xsl:when test="(parent::mc:Choice or parent::mc:Fallback) and ancestor::mc:AlternateContent[1][parent::w:r]">
		      <xsl:copy>
		        <xsl:apply-templates select="node()"/> <!--  drop @ -->
		      </xsl:copy>
  		</xsl:when>
  		<xsl:when test="@dfx:delete='true'">
			<xsl:variable name="id" 
						select="java:org.docx4j.diff.Differencer.getId()" />
		    <w:del w:id="{$id}" w:author="{$author}" w:date="{$date}">  <!--  w:date is optional -->
		      <w:r>
			      <xsl:copy>
			        <xsl:apply-templates select="node()"/> <!--  drop @ -->
			      </xsl:copy>
		      </w:r>
		    </w:del>    		
  		</xsl:when>
  		<xsl:when test="@dfx:insert='true'">
			<xsl:variable name="id" 
						select="java:org.docx4j.diff.Differencer.getId()" />
		    <w:ins w:id="{$id}" w:author="{$author}" w:date="{$date}">  <!--  w:date is optional -->
		      <w:r>
			      <xsl:copy>
			        <xsl:apply-templates select="node()"/> <!--  drop @ -->
			      </xsl:copy>
		      </w:r>
		    </w:ins>    		  		
  		</xsl:when>
  		<xsl:otherwise>
		      <w:r>
			      <xsl:copy>
			        <xsl:apply-templates select="node()"/> <!--  drop @, though there shouldn't be any -->
			      </xsl:copy>
		      </w:r>
  		</xsl:otherwise>
	</xsl:choose>  		
  
  </xsl:template>
    
    
    <xsl:template match="a:blip" priority="5">
    
    	<xsl:choose>
		    <!--  case (1) drawing deleted (ie present in RHS only)        -->
    		<xsl:when test="@dfx:delete='true'">
    			<!--  Handle link|embed -->
    			<xsl:choose>
    				<xsl:when test="count(@del:link)=1">
    					<xsl:variable name="oldid" select="string(@del:link)" />
    					<xsl:variable name="newid" select="concat($oldid, 'R', $relsDiffIdentifier)" /> <!--  From RIGHT rels -->
    					<xsl:variable name="dummy" 
    					     select="java:org.docx4j.diff.Differencer.registerRelationship(
    					     	$Differencer, $docPartRelsRight, $oldid, $newid)" />
    					<a:blip r:link="{$newid}" />
    				</xsl:when>
    				<xsl:otherwise> <!--  r:embed -->
    					<xsl:variable name="oldid" select="string(@del:embed)" />
    					<xsl:variable name="newid" select="concat($oldid, 'R', $relsDiffIdentifier)" /> <!--  From RIGHT rels -->
    					<xsl:variable name="dummy" 
    					     select="java:org.docx4j.diff.Differencer.registerRelationship(
    					     	$Differencer, $docPartRelsRight, $oldid, $newid)" />
    					<a:blip r:embed="{$newid}" />    				
    				</xsl:otherwise>
    			</xsl:choose>    		
    		</xsl:when>
		  <!--  cases:
		        (2) drawing, inserted in LHS
		        (3) normal drawing, present in LHS & RHS  
		    -->
			<xsl:otherwise>
    			<!--  Handle link|embed -->
    			
				<xsl:variable name="logdummy" 
					select="java:org.docx4j.diff.Differencer.log('in a:blip, case 2 and 3')" /> 
    			
    			<xsl:choose>
    				<xsl:when test="count(@r:link)=1">
    					<xsl:variable name="oldid" select="string(@r:link)" />
    					<xsl:variable name="newid" select="concat($oldid, 'L', $relsDiffIdentifier)" /> <!--  LEFT -->
    					<xsl:variable name="dummy" 
    					     select="java:org.docx4j.diff.Differencer.registerRelationship(
    					     	$Differencer, $docPartRelsLeft, $oldid, $newid)" />
    					<a:blip r:link="{$newid}" />
    				</xsl:when>
    				<xsl:otherwise> <!--  r:embed -->
    					<xsl:variable name="oldid" select="string(@r:embed)" />
    					<xsl:variable name="newid" select="concat($oldid, 'L', $relsDiffIdentifier)" /> <!--  LEFT -->
    					<xsl:variable name="dummy" 
    					     select="java:org.docx4j.diff.Differencer.registerRelationship(
    					     	$Differencer, $docPartRelsLeft, $oldid, $newid)" />
    					<a:blip r:embed="{$newid}" />    				
    				</xsl:otherwise>
    			</xsl:choose>    					
			</xsl:otherwise>
		</xsl:choose>    
    
    </xsl:template>

	<!--  Recover deleted drawing 
	
		<w:drawing dfx:delete="true">
		    <wp:inline dfx:delete="true">
		        <wp:extent dfx:delete="true" del:cx="1533525" del:cy="1000125" />
		        <wp:effectExtent dfx:delete="true" del:b="0" del:l="19050" del:r="9525" del:t="0" />
		        <wp:docPr dfx:delete="true" del:id="2" del:name="Picture 1" />
		        <wp:cNvGraphicFramePr dfx:delete="true">
		            <a:graphicFrameLocks dfx:delete="true" del:noChangeAspect="true" />
		        </wp:cNvGraphicFramePr>
		        <a:graphic dfx:delete="true">
		            <a:graphicData dfx:delete="true" del:uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
		                <pic:pic dfx:delete="true">
		                    <pic:nvPicPr dfx:delete="true">
		                        <pic:cNvPr dfx:delete="true" del:id="0" del:name="Picture 1" />
		                        <pic:cNvPicPr dfx:delete="true">
		                            <a:picLocks dfx:delete="true" del:noChangeArrowheads="true" del:noChangeAspect="true" />
		                        </pic:cNvPicPr>
		                    </pic:nvPicPr>
		                    <pic:blipFill dfx:delete="true">
		                        <a:blip dfx:delete="true" del:link="rId4" />
		                        <a:srcRect dfx:delete="true" />
		                        <a:stretch dfx:delete="true">
		                            <a:fillRect dfx:delete="true" />
		                        </a:stretch>
		                    </pic:blipFill>
		                    <pic:spPr dfx:delete="true" del:bwMode="auto">
		                        <a:xfrm dfx:delete="true">
		                            <a:off dfx:delete="true" del:x="0" del:y="0" />
		                            <a:ext dfx:delete="true" del:cx="1533525" del:cy="1000125" />
		                        </a:xfrm>
		                        <a:prstGeom dfx:delete="true" del:prst="rect">
		                            <a:avLst dfx:delete="true" />
		                        </a:prstGeom>
		                        <a:noFill dfx:delete="true" />
		                        <a:ln dfx:delete="true" del:w="9525">
		                            <a:noFill dfx:delete="true" />
		                            <a:miter dfx:delete="true" del:lim="800000" />
		                            <a:headEnd dfx:delete="true" />
		                            <a:tailEnd dfx:delete="true" />
		                        </a:ln>
		                    </pic:spPr>
		                </pic:pic>
		            </a:graphicData>
		        </a:graphic>
		    </wp:inline>
		</w:drawing>	
	-->
	
	<xsl:template match="@dfx:delete[ancestor::w:drawing]" priority="5"/>
    
    <!--  all the deleted attributes are just in the default namespace -->
	<xsl:template match="@del:*[ancestor::w:drawing]"  priority="5">
		<xsl:call-template name="deleted-attribute"><xsl:with-param name="unlisted" select="'none'"/></xsl:call-template>
	</xsl:template>
    
	<!-- (a deleted drawing's own elements: a text box's paragraphs are a story, handled as the body's are) -->
	<xsl:template match="*[@dfx:delete][ancestor::*[self::w:drawing or self::w:txbxContent][1][self::w:drawing]]" priority="4">
      <xsl:copy>
        <xsl:apply-templates select="@*|node()"/>
      </xsl:copy>
	</xsl:template>

	<!-- Equations, marked as Word marks a change in one: inside the math run (m:r), a deleted piece of its text an
	     m:t in a w:del, an inserted one an m:t in a w:ins.  Until 17.3.8 the text template wrote an equation's text as
	     w:r/w:t inside its m:t, which JAXB can't read: every equation of a redline came out empty (and the
	     unreadable part was read again through docx4j's preprocessor), and a deleted one went with its structure. -->

	<!-- a run's text: each piece its own m:t, one diffx marks deleted in a w:del, one it marks inserted in a w:ins,
	     and text it leaves unmarked (shared by both documents, even in a run deleted or inserted whole) as it is -->
	<xsl:template name="math-text">
		<xsl:for-each select="node()">
			<xsl:choose>
				<xsl:when test="self::dfx:del or self::del">
					<w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
						<m:t xml:space="preserve"><xsl:value-of select="."/></m:t>
					</w:del>
				</xsl:when>
				<xsl:when test="self::dfx:ins or self::ins">
					<w:ins w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
						<m:t xml:space="preserve"><xsl:value-of select="."/></m:t>
					</w:ins>
				</xsl:when>
				<xsl:otherwise>
					<m:t xml:space="preserve"><xsl:value-of select="."/></m:t>
				</xsl:otherwise>
			</xsl:choose>
		</xsl:for-each>
	</xsl:template>

	<xsl:template match="m:t[dfx:del or del or dfx:ins or ins]" priority="3">
		<xsl:call-template name="math-text"/>
	</xsl:template>

	<!-- an equation, or a run of one, deleted or inserted whole: its structure kept, each run's text in a w:del or w:ins -->
	<!-- (and a structure of an equation which is in both documents, m:sSup, m:d, m:f .., deleted or inserted whole) -->
	<xsl:template match="m:oMathPara[@dfx:delete] | m:oMath[@dfx:delete][not(parent::m:oMathPara[@dfx:delete])] | m:r[@dfx:delete][not(ancestor::m:oMath[@dfx:delete])]
	                   | m:oMath[not(@dfx:delete)]/m:*[@dfx:delete]" priority="3">
		<xsl:apply-templates select="." mode="deleted-math"/>
	</xsl:template>
	<xsl:template match="m:oMathPara[@dfx:insert] | m:oMath[@dfx:insert][not(parent::m:oMathPara[@dfx:insert])] | m:r[@dfx:insert][not(ancestor::m:oMath[@dfx:insert])]
	                   | m:oMath[not(@dfx:insert)]/m:*[@dfx:insert]" priority="3">
		<xsl:apply-templates select="." mode="inserted-math"/>
	</xsl:template>

	<!-- A structure deleted or inserted is marked in its control properties: m:ctrlPr holds a w:del or w:ins, the
	     properties inside it, as Word writes it (CR-096 section 3.13).  Until 17.3.8 only the runs' text was marked,
	     so that accepting a deletion (or rejecting an insertion) left the structure standing, empty.  (A structure
	     with no m:ctrlPr has nowhere to carry the mark, and is written as before.) -->
	<xsl:template match="m:ctrlPr" mode="deleted-math">
		<m:ctrlPr>
			<w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
				<xsl:if test="w:rPr[not(@dfx:insert)]"><w:rPr><xsl:apply-templates select="w:rPr[not(@dfx:insert)]/*[not(@dfx:insert)][not(self::w:rPrChange)]" mode="older-props"/></w:rPr></xsl:if>
			</w:del>
		</m:ctrlPr>
	</xsl:template>
	<xsl:template match="m:ctrlPr" mode="inserted-math">
		<m:ctrlPr>
			<w:ins w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
				<xsl:if test="w:rPr[not(@dfx:delete)]"><w:rPr><xsl:apply-templates select="w:rPr[not(@dfx:delete)]/*[not(@dfx:delete)][not(self::w:rPrChange)]" mode="newer-props"/></w:rPr></xsl:if>
			</w:ins>
		</m:ctrlPr>
	</xsl:template>

	<!-- A structure in both documents with a change inside it is replaced, as Word writes it (CR-096 section 3.13,
	     an edited m:d inside an m:sSup): the older structure whole, deleted, then the newer whole, inserted, each
	     with its control properties marked and every run's text in a w:del or w:ins.  The two are read out of
	     diffx's one: the older is what it marks deleted and what it leaves unmarked, the newer what it marks
	     inserted and what it leaves unmarked.  Until 17.3.8 the one structure stood, a changed run holding both a
	     w:ins and a w:del.  (A run of the equation's own, m:oMath/m:r, is still written so: Word's form for a run.) -->
	<xsl:template match="m:oMath[not(@dfx:delete or @dfx:insert)]/m:*[not(self::m:r)][not(@dfx:delete or @dfx:insert)]
	                       [descendant::dfx:del or descendant::del or descendant::dfx:ins or descendant::ins or descendant::*[@dfx:insert or @dfx:delete]
	                        or descendant-or-self::*/@*[namespace-uri()='http://www.topologi.com/2005/Diff-X/Delete' or namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert']]" priority="4">
		<xsl:choose>
			<!-- Word for Mac writes the newer structure, inserted, first (CR-096 phase 7, section 3.18: round w14's math-c) -->
			<xsl:when test="$insertionFirst = 'true'">
				<xsl:apply-templates select="." mode="newer-math"/>
				<xsl:apply-templates select="." mode="older-math"/>
			</xsl:when>
			<xsl:otherwise>
		<xsl:apply-templates select="." mode="older-math"/>
		<xsl:apply-templates select="." mode="newer-math"/>
			</xsl:otherwise>
		</xsl:choose>
	</xsl:template>

	<xsl:template match="*" mode="older-math">
		<xsl:copy>
			<!-- its attributes as the older had them: not one the newer added; one whose value changed, or which the newer dropped, as it was -->
			<xsl:for-each select="@*[not(namespace-uri()='http://www.topologi.com/2005/Diff-X' or namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert' or namespace-uri()='http://www.topologi.com/2005/Diff-X/Delete')]">
				<xsl:variable name="local" select="local-name()"/>
				<xsl:if test="not(../@*[namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert'][local-name()=$local])"><xsl:copy/></xsl:if>
			</xsl:for-each>
			<xsl:apply-templates select="@del:*" mode="deleted-attributes"/>
			<xsl:apply-templates select="node()" mode="older-math"/>
		</xsl:copy>
	</xsl:template>
	<xsl:template match="*[@dfx:insert]" mode="older-math" priority="2"/>
	<xsl:template match="text()" mode="older-math"/>
	<xsl:template match="m:ctrlPr" mode="older-math" priority="1">
		<m:ctrlPr>
			<w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
				<xsl:if test="w:rPr[not(@dfx:insert)]"><w:rPr><xsl:apply-templates select="w:rPr[not(@dfx:insert)]/*[not(@dfx:insert)][not(self::w:rPrChange)]" mode="older-props"/></w:rPr></xsl:if>
			</w:del>
		</m:ctrlPr>
	</xsl:template>
	<xsl:template match="m:r/w:rPr" mode="older-math" priority="1">
		<w:rPr><xsl:apply-templates select="*[not(@dfx:insert)][not(self::w:rPrChange)]" mode="older-props"/></w:rPr>
	</xsl:template>
	<xsl:template match="m:t" mode="older-math" priority="1">
		<xsl:variable name="text"><xsl:for-each select="text() | dfx:del | del"><xsl:value-of select="."/></xsl:for-each></xsl:variable>
		<w:del w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
			<m:t xml:space="preserve"><xsl:value-of select="$text"/></m:t>
		</w:del>
	</xsl:template>

	<xsl:template match="*" mode="newer-math">
		<xsl:copy>
			<xsl:copy-of select="@*[not(namespace-uri()='http://www.topologi.com/2005/Diff-X' or namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert' or namespace-uri()='http://www.topologi.com/2005/Diff-X/Delete')]"/>
			<xsl:apply-templates select="node()" mode="newer-math"/>
		</xsl:copy>
	</xsl:template>
	<xsl:template match="*[@dfx:delete]" mode="newer-math" priority="2"/>
	<xsl:template match="text()" mode="newer-math"/>
	<xsl:template match="m:ctrlPr" mode="newer-math" priority="1">
		<m:ctrlPr>
			<w:ins w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
				<xsl:if test="w:rPr[not(@dfx:delete)]"><w:rPr><xsl:apply-templates select="w:rPr[not(@dfx:delete)]/*[not(@dfx:delete)][not(self::w:rPrChange)]" mode="newer-props"/></w:rPr></xsl:if>
			</w:ins>
		</m:ctrlPr>
	</xsl:template>
	<xsl:template match="m:r/w:rPr" mode="newer-math" priority="1">
		<w:rPr><xsl:apply-templates select="*[not(@dfx:delete)][not(self::w:rPrChange)]" mode="newer-props"/></w:rPr>
	</xsl:template>
	<xsl:template match="m:t" mode="newer-math" priority="1">
		<xsl:variable name="text"><xsl:for-each select="text() | dfx:ins | ins"><xsl:value-of select="."/></xsl:for-each></xsl:variable>
		<w:ins w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
			<m:t xml:space="preserve"><xsl:value-of select="$text"/></m:t>
		</w:ins>
	</xsl:template>

	<xsl:template match="*" mode="deleted-math">
		<xsl:copy>
			<xsl:apply-templates select="@*" mode="deleted-attributes"/>
			<xsl:apply-templates select="node()" mode="deleted-math"/>
		</xsl:copy>
	</xsl:template>
	<xsl:template match="*" mode="inserted-math">
		<xsl:copy>
			<xsl:apply-templates select="@*|node()" mode="inserted-math"/>
		</xsl:copy>
	</xsl:template>
	<!-- (a deleted element's attributes: the deleted-attributes mode; an element in it diffx matched keeps its own) -->
	<xsl:template match="@*[namespace-uri()='http://www.topologi.com/2005/Diff-X' or namespace-uri()='http://www.topologi.com/2005/Diff-X/Insert']" mode="inserted-math"/>
	<xsl:template match="@*" mode="inserted-math"><xsl:copy/></xsl:template>
	<xsl:template match="m:t" mode="deleted-math"><xsl:call-template name="math-text"/></xsl:template>
	<xsl:template match="m:t" mode="inserted-math"><xsl:call-template name="math-text"/></xsl:template>
	<xsl:template match="text()" mode="deleted-math"/>
	<xsl:template match="text()" mode="inserted-math"/>

	<!-- A drawing's own values (wp:align's left, wp:posOffset's offset ..) that diffx marks deleted or inserted
	     (<del>left</del>): the text itself.  A text box's paragraphs are the document's text, marked as ever.
	     Until 17.3.8 such a value became a w:del or w:ins revision inside the element, which held text only, so
	     the value was lost (an empty wp:positionH, which the schema forbids). -->
	<xsl:template match="dfx:del[ancestor::*[self::w:drawing or self::w:txbxContent][1][self::w:drawing]]
	                   | del[ancestor::*[self::w:drawing or self::w:txbxContent][1][self::w:drawing]]
	                   | dfx:ins[ancestor::*[self::w:drawing or self::w:txbxContent][1][self::w:drawing]]
	                   | ins[ancestor::*[self::w:drawing or self::w:txbxContent][1][self::w:drawing]]" priority="6">
		<xsl:value-of select="."/>
	</xsl:template>
	<!-- the same in a changed drawing's two copies, each with its own side's values only -->
	<xsl:template match="dfx:del|del" mode="deletedimage" priority="6"><xsl:value-of select="."/></xsl:template>
	<xsl:template match="dfx:ins|ins" mode="deletedimage" priority="6"/>
	<xsl:template match="dfx:ins|ins" mode="insertedimage" priority="6"><xsl:value-of select="."/></xsl:template>
	<xsl:template match="dfx:del|del" mode="insertedimage" priority="6"/>

	<!--  Fix inserted drawing?  No, nothing to do here, since @dfx:insert="true"
	      is removed above.   
	
		<w:r dfx:insert="true"><w:rPr dfx:insert="true"><w:noProof dfx:insert="true" />
		    </w:rPr>
		    <w:drawing dfx:insert="true">
		        <wp:inline dfx:insert="true">
		            <wp:extent dfx:insert="true" cx="457200" cy="400050" />
		            <wp:effectExtent dfx:insert="true" b="0" l="19050" r="0" t="0" />
		            <wp:docPr dfx:insert="true" id="5" name="Picture 3" />
		            <wp:cNvGraphicFramePr dfx:insert="true">
		                <a:graphicFrameLocks dfx:insert="true" noChangeAspect="true" />
		            </wp:cNvGraphicFramePr>
		            <a:graphic dfx:insert="true">
		                <a:graphicData dfx:insert="true" uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
		                    <pic:pic dfx:insert="true">
		                        <pic:nvPicPr dfx:insert="true">
		                            <pic:cNvPr dfx:insert="true" id="0" name="Picture 3" />
		                            <pic:cNvPicPr dfx:insert="true">
		                                <a:picLocks dfx:insert="true" noChangeArrowheads="true" noChangeAspect="true" />
		                            </pic:cNvPicPr>
		                        </pic:nvPicPr>
		                        <pic:blipFill dfx:insert="true">
		                            <a:blip dfx:insert="true" r:link="rId6" />
		                            <a:srcRect dfx:insert="true" />
		                            <a:stretch dfx:insert="true">
		                                <a:fillRect dfx:insert="true" />
		                            </a:stretch>
		                        </pic:blipFill>
		                        <pic:spPr dfx:insert="true" bwMode="auto">
		                            <a:xfrm dfx:insert="true">
		                                <a:off dfx:insert="true" x="0" y="0" />
		                                <a:ext dfx:insert="true" cx="457200" cy="400050" />
		                            </a:xfrm>
		                            <a:prstGeom dfx:insert="true" prst="rect">
		                                <a:avLst dfx:insert="true" />
		                            </a:prstGeom>
		                            <a:noFill dfx:insert="true" />
		                            <a:ln dfx:insert="true" w="9525">
		                                <a:noFill dfx:insert="true" />
		                                <a:miter dfx:insert="true" lim="800000" />
		                                <a:headEnd dfx:insert="true" />
		                                <a:tailEnd dfx:insert="true" />
		                            </a:ln>
		                        </pic:spPr>
		                    </pic:pic>
		                </a:graphicData>
		            </a:graphic>
		        </wp:inline>
		    </w:drawing>
		</w:r>	
		
	-->

  <!--  w:hyperlink            @r:id  
  
	  <w:hyperlink dfx:insert="true" r:id="rId5" w:history="true">
	  	<w:r>
	  		<w:rPr dfx:insert="true"><w:rStyle dfx:insert="true" w:val="Hyperlink" /></w:rPr>
	  		<w:t>
	  			<ins>http://slashdot.org</ins>
	  			<del>3</del>
	  		</w:t>
	  	</w:r>
	  </w:hyperlink>
	  
	  Word 2007 tracks the insertion/deletion of hyperlinks using 
	  w:ins and w:del around the corresponding fields.
	  
	  We could replicate that, I guess.
	  
	  But for now, *we don't track the hyperlink itself*; just the text inside it. 
	  	    
  
  -->
  <xsl:template match="w:hyperlink" priority="5">
  
  	<xsl:choose>
  		<xsl:when test="@dfx:delete='true'">
			<xsl:variable name="id" 
						select="java:org.docx4j.diff.Differencer.getId()" />
		    
				<xsl:variable name="oldid" select="string(@del:id)" />
				<xsl:variable name="newid" select="concat($oldid, 'R', $relsDiffIdentifier)" /> <!--  From RIGHT rels -->
				<xsl:variable name="dummy" 
				     select="java:org.docx4j.diff.Differencer.registerRelationship(
				     	$Differencer, $docPartRelsRight, $oldid, $newid)" />
				<w:hyperlink>
					<xsl:if test="$oldid!=''"><xsl:attribute name="r:id"><xsl:value-of select="$newid"/></xsl:attribute></xsl:if>
			    	<xsl:apply-templates select="@*[not(local-name()='id' and namespace-uri()='http://schemas.openxmlformats.org/officeDocument/2006/relationships')]|node()"/>
				</w:hyperlink>
  		</xsl:when>
  		<xsl:when test="@dfx:insert='true'">
			<xsl:variable name="id" 
						select="java:org.docx4j.diff.Differencer.getId()" />
				<xsl:variable name="oldid" select="string(@r:id)" />
				<xsl:variable name="newid" select="concat($oldid, 'L', $relsDiffIdentifier)" /> <!--  LEFT -->
				<xsl:variable name="dummy" 
				     select="java:org.docx4j.diff.Differencer.registerRelationship(
				     	$Differencer, $docPartRelsLeft, $oldid, $newid)" />
				<w:hyperlink>
					<!-- a hyperlink to a bookmark (w:anchor) names no relationship: until 17.3.8 it was given
					     r:id="L..." all the same, which resolved to nothing -->
					<xsl:if test="$oldid!=''"><xsl:attribute name="r:id"><xsl:value-of select="$newid"/></xsl:attribute></xsl:if>
			    	<xsl:apply-templates select="@*[not(local-name()='id' and namespace-uri()='http://schemas.openxmlformats.org/officeDocument/2006/relationships')]|node()"/>
				</w:hyperlink>
  		</xsl:when>
  		<xsl:otherwise>
				<xsl:variable name="oldid" select="string(@r:id)" />
				<xsl:variable name="newid" select="concat($oldid, 'L', $relsDiffIdentifier)" /> <!--  LEFT -->
				<xsl:variable name="dummy" 
				     select="java:org.docx4j.diff.Differencer.registerRelationship(
				     	$Differencer, $docPartRelsLeft, $oldid, $newid)" />
				<w:hyperlink>
					<!-- a hyperlink to a bookmark (w:anchor) names no relationship: until 17.3.8 it was given
					     r:id="L..." all the same, which resolved to nothing -->
					<xsl:if test="$oldid!=''"><xsl:attribute name="r:id"><xsl:value-of select="$newid"/></xsl:attribute></xsl:if>
			    	<xsl:apply-templates select="@*[not(local-name()='id' and namespace-uri()='http://schemas.openxmlformats.org/officeDocument/2006/relationships')]|node()"/>
				</w:hyperlink>
  		</xsl:otherwise>
	</xsl:choose>  		
  
  </xsl:template>
  
  <!--  
    TODO        
        w:object/v:imagedata
        
        w:object/o:OLEObject  
    
  -->

  <!--  comments, footnotes, endnotes are simply stripped.
        Handling these properly requires composing new parts,
        for which an extension function similar to
        registerRelationship would be required.
        
        Quite feasible, but a TODO. -->
  <xsl:template match="w:commentReference | w:commentRangeStart | w:commentRangeEnd" />

  <xsl:template match="w:footnoteReference | w:endnoteReference" />





  <xsl:template match="dfx:ins|ins" > <!--  2018 Feb: both these occur! -->
    <xsl:variable name="id" 
                select="java:org.docx4j.diff.Differencer.getId()" />
    <w:ins w:id="{$id}" w:author="{$author}" w:date="{$date}">  <!--  w:date is optional -->
          <xsl:apply-templates select="@*|node()"/>
        <!--   
              <w:r>
                <xsl:apply-templates select="../../w:rPr" mode="omitDeletions"/>
                <w:t xml:space="preserve"><xsl:value-of select="."/></w:t>
              </w:r>
         -->
    </w:ins>
    
  </xsl:template>

  <xsl:template match="dfx:del|del" > <!--  2018 Feb: both these occur! -->
    <xsl:variable name="id" 
                select="java:org.docx4j.diff.Differencer.getId()" />
    <w:del w:id="{$id}" w:author="{$author}" w:date="{$date}">  <!--  w:date is optional -->
          <xsl:apply-templates select="@*|node()"/>
        <!--   
          <w:r>
          	<xsl:apply-templates select="../../w:rPr"/>
            <w:delText><xsl:value-of select="."/></w:delText>
          </w:r>
         -->
    </w:del>
    
  </xsl:template>



<!--  special case where diffx picks up a delete and insert as changes 
      to a single w:drawing  
      
      A new w:drawing inserted next to an existing w:drawing seems to
      confuse diffx, leading it to produce something which
      includes:
      
									
									<a:prstGeom dfx:insert="true"
										prst="rect">
										<a:avLst dfx:insert="true" />
									</a:prstGeom>
									<a:noFill dfx:insert="true" />
									<a:ln dfx:insert="true" w="9525">
										<a:noFill dfx:insert="true" />
										<a:miter dfx:insert="true"
											lim="800000" />
										<a:headEnd dfx:insert="true" />
										<a:tailEnd dfx:insert="true" />
									</a:ln>
									
									
									<a:prstGeom dfx:delete="true"
										del:prst="rect">
										<a:avLst dfx:delete="true" />
									</a:prstGeom>
									<a:noFill dfx:delete="true" />
									<a:ln dfx:delete="true"
										del:w="9525">
										<a:noFill dfx:delete="true" />
										<a:miter dfx:delete="true"
											del:lim="800000" />
										<a:headEnd dfx:delete="true" />
										<a:tailEnd dfx:delete="true" />
									</a:ln>

		WORKAROUND: In an effort to avoid using this template on something which
		includes that, instead of 
		
			match="w:drawing[not(@dfx:delete='true') and not(@dfx:insert='true') and 
						(descendant::*/@del:* or descendant::*/@dfx:*)] "
						
		require descendant::wp:docPr to have @del:*.
		
		NB also, there is a strange problem in which templates of mode deletedimage,
		insertedimage don't seem to be doing the right thing with 
		attributes if @dfx:insert="true" or @dfx:delete="true" is true???
		The WORKAROUND hides this...
		
      
      -->      
<xsl:template match="w:drawing[not(@dfx:delete='true') and not(@dfx:insert='true') and 
			(descendant::wp:docPr/@del:*)] " priority="4">
			
	<xsl:variable name="logdummy" 
		select="java:org.docx4j.diff.Differencer.log('Special case .. bifurcating w:drawing diff')" /> 
			
	<xsl:variable name="id" 
						select="java:org.docx4j.diff.Differencer.getId()" />
			<!--  a copy of it deleted -->
		    <w:del w:id="{$id}" w:author="{$author}" w:date="{$date}">  <!--  w:date is optional -->
		      <w:r>
			      <xsl:copy>
			        <xsl:apply-templates select="node()" mode="deletedimage"/> <!--  drop @ -->
			      </xsl:copy>
		      </w:r>
		    </w:del>    		
	
			<!--  a copy of it inserted -->
			<xsl:variable name="id2" 
						select="java:org.docx4j.diff.Differencer.getId()" />
		    <w:ins w:id="{$id2}" w:author="{$author}" w:date="{$date}">  <!--  w:date is optional -->
		      <w:r>
			      <xsl:copy>
			        <xsl:apply-templates select="node()" mode="insertedimage" /> <!--  drop @ -->
			      </xsl:copy>
		      </w:r>
		    </w:ins>    		  		

</xsl:template>

  <xsl:template match="@*|node()" mode="deletedimage">
    <xsl:copy>
      <xsl:apply-templates select="@*|node()" mode="deletedimage"/>
    </xsl:copy>
  </xsl:template>
  
  <!--  WORKAROUND 2 .. this is currently untested.  To test it, 
        you have to disable Workaround 1, then test on a document
        in which a new image is inserted next to an existing one.  -->
  
	    <!--  If there is an unexpected mixture of delete and insert,
	          in deletedimage mode, lets try keeping the deleted bit
	          (as opposed to the inserted bit?) -->  
		<xsl:template match="@dfx:delete" priority="5" mode="deletedimage"/>    
		<xsl:template match="@del:*"  priority="5" mode="deletedimage">
			<xsl:call-template name="deleted-attribute"><xsl:with-param name="unlisted" select="'none'"/></xsl:call-template>
		</xsl:template>
		<xsl:template match="*[@dfx:insert]" priority="5" mode="deletedimage" />	
		    
	    <!--  If there is an unexpected mixture of delete and insert,
	          in insertedimage mode, lets try keeping the inserted bit
	          (as opposed to the deleted bit?) -->  
		<xsl:template match="@dfx:insert" priority="5" mode="insertedimage"/>    
		<xsl:template match="*[@dfx:delete]" priority="5" mode="insertedimage" />	
    
  <!-- end WORKAROUND 2 .. this is untested -->
  

  <xsl:template match="@*|node()" mode="insertedimage">
    <xsl:copy>
      <xsl:apply-templates select="@*|node()" mode="insertedimage"/>
    </xsl:copy>
  </xsl:template>

    <xsl:template match="wp:extent|a:ext"  mode="deletedimage">
    
    	<xsl:variable name="cx">
    		<xsl:choose>
    			<xsl:when test="@del:cx">
    				<xsl:value-of select="string(@del:cx)"/>
    			</xsl:when>
    			<xsl:otherwise>
    				<xsl:value-of select="string(@cx)"/>
				</xsl:otherwise>
			</xsl:choose>
		</xsl:variable>
		    			
    	<xsl:variable name="cy">
    		<xsl:choose>
    			<xsl:when test="@del:cy">
    				<xsl:value-of select="string(@del:cy)"/>
    			</xsl:when>
    			<xsl:otherwise>
    				<xsl:value-of select="string(@cy)"/>
				</xsl:otherwise>
			</xsl:choose>
		</xsl:variable>
		
		<xsl:choose>
			<xsl:when test="self::wp:extent">
				<wp:extent cx="{$cx}" cy="{$cy}" />
			</xsl:when>		
			<xsl:when test="self::a:ext">
				<a:ext cx="{$cx}" cy="{$cy}" />
			</xsl:when>		
		</xsl:choose>	

</xsl:template>

<!--  

 <wp:docPr id="3" name="Picture 3" del:id="1" del:name="Picture 1" /> 

 <pic:cNvPr id="0" name="Picture 3" del:name="Picture 1" />

-->
    <xsl:template match="wp:docPr|pic:cNvPr"  mode="deletedimage">
    
    	<xsl:variable name="id">
    		<xsl:choose>
    			<xsl:when test="@del:id">
    				<xsl:value-of select="string(@del:id)"/>
    			</xsl:when>
    			<xsl:otherwise>
    				<xsl:value-of select="string(@id)"/>
				</xsl:otherwise>
			</xsl:choose>
		</xsl:variable>
		    			
    	<xsl:variable name="name">
    		<xsl:choose>
    			<xsl:when test="@del:name">
    				<xsl:value-of select="string(@del:name)"/>
    			</xsl:when>
    			<xsl:otherwise>
    				<xsl:value-of select="string(@name)"/>
				</xsl:otherwise>
			</xsl:choose>
		</xsl:variable>
		
		<xsl:choose>
			<xsl:when test="self::wp:docPr">
				<wp:docPr id="{$id}" name="{$name}" />
			</xsl:when>		
			<xsl:when test="self::pic:cNvPr">
				<pic:cNvPr id="{$id}" name="{$name}" />
			</xsl:when>		
		</xsl:choose>	

</xsl:template>


    <!--  xsl:template match="wp:extent"  mode="insertedimage"
    
    		nothing special needed for this
    
    -->
  
  <!--  TODO: consolidate the following 2 templates to call a single named template,
        and pass in parameters LorR, and $docpartRels -->

    <xsl:template match="a:blip"  mode="deletedimage">
    
  			<xsl:choose>
  				<xsl:when test="count(@del:link)=1">
  					<xsl:variable name="oldid" select="string(@del:link)" />
  					<xsl:variable name="newid" select="concat($oldid, 'R', $relsDiffIdentifier)" /> <!--  From RIGHT rels -->
  					<xsl:variable name="dummy" 
  					     select="java:org.docx4j.diff.Differencer.registerRelationship(
  					     	$Differencer, $docPartRelsRight, $oldid, $newid)" />
  					<a:blip r:link="{$newid}" />
  				</xsl:when>
  				<xsl:when test="count(@del:link)=1">
  					<xsl:variable name="oldid" select="string(@del:embed)" />
  					<xsl:variable name="newid" select="concat($oldid, 'R', $relsDiffIdentifier)" /> <!--  From RIGHT rels -->
  					<xsl:variable name="dummy" 
  					     select="java:org.docx4j.diff.Differencer.registerRelationship(
  					     	$Differencer, $docPartRelsRight, $oldid, $newid)" />
  					<a:blip r:embed="{$newid}" />    				
  				</xsl:when>
  				<xsl:when test="count(@r:link)=1">
  					<xsl:variable name="oldid" select="string(@r:link)" />
  					<xsl:variable name="newid" select="concat($oldid, 'R', $relsDiffIdentifier)" /> <!--  From RIGHT rels -->
  					<xsl:variable name="dummy" 
  					     select="java:org.docx4j.diff.Differencer.registerRelationship(
  					     	$Differencer, $docPartRelsRight, $oldid, $newid)" />
  					<a:blip r:link="{$newid}" />
  				</xsl:when>
  				<xsl:when test="count(@r:embed)=1">
  					<xsl:variable name="oldid" select="string(@r:embed)" />
  					<xsl:variable name="newid" select="concat($oldid, 'R', $relsDiffIdentifier)" /> <!--  From RIGHT rels -->
  					<xsl:variable name="dummy" 
  					     select="java:org.docx4j.diff.Differencer.registerRelationship(
  					     	$Differencer, $docPartRelsRight, $oldid, $newid)" />
  					<a:blip r:embed="{$newid}" />
  				</xsl:when>
   				<xsl:otherwise> <!--  unexpected -->
   					<xsl:variable name="logdummy" 
						select="java:org.docx4j.diff.Differencer.log('UNEXPECTED - how to handle this a:blip?')" /> 
   				
				    <xsl:copy>
				      <xsl:apply-templates select="@*|node()" /> <!--  revert to normal mode -->
				    </xsl:copy>
   				</xsl:otherwise>
  			</xsl:choose>    		
    
    </xsl:template>

    <xsl:template match="a:blip"  mode="insertedimage">

  			<xsl:choose>
  				<xsl:when test="count(@del:link)=1">
  					<xsl:variable name="oldid" select="string(@del:link)" />
  					<xsl:variable name="newid" select="concat($oldid, 'L', $relsDiffIdentifier)" /> <!--  From RIGHT rels -->
  					<xsl:variable name="dummy" 
  					     select="java:org.docx4j.diff.Differencer.registerRelationship(
  					     	$Differencer, $docPartRelsLeft, $oldid, $newid)" />
  					<a:blip r:link="{$newid}" />
  				</xsl:when>
  				<xsl:when test="count(@del:link)=1">
  					<xsl:variable name="oldid" select="string(@del:embed)" />
  					<xsl:variable name="newid" select="concat($oldid, 'L', $relsDiffIdentifier)" /> <!--  From RIGHT rels -->
  					<xsl:variable name="dummy" 
  					     select="java:org.docx4j.diff.Differencer.registerRelationship(
  					     	$Differencer, $docPartRelsLeft, $oldid, $newid)" />
  					<a:blip r:embed="{$newid}" />    				
  				</xsl:when>
  				<xsl:when test="count(@r:link)=1">
  					<xsl:variable name="oldid" select="string(@r:link)" />
  					<xsl:variable name="newid" select="concat($oldid, 'L', $relsDiffIdentifier)" /> <!--  From RIGHT rels -->
  					<xsl:variable name="dummy" 
  					     select="java:org.docx4j.diff.Differencer.registerRelationship(
  					     	$Differencer, $docPartRelsLeft, $oldid, $newid)" />
  					<a:blip r:link="{$newid}" />
  				</xsl:when>
  				<xsl:when test="count(@r:embed)=1">
  					<xsl:variable name="oldid" select="string(@r:embed)" />
  					<xsl:variable name="newid" select="concat($oldid, 'L', $relsDiffIdentifier)" /> <!--  From RIGHT rels -->
  					<xsl:variable name="dummy" 
  					     select="java:org.docx4j.diff.Differencer.registerRelationship(
  					     	$Differencer, $docPartRelsLeft, $oldid, $newid)" />
  					<a:blip r:embed="{$newid}" />
  				</xsl:when>
   				<xsl:otherwise> <!--  unexpected -->
   					<xsl:variable name="logdummy" 
						select="java:org.docx4j.diff.Differencer.log('UNEXPECTED - how to handle this a:blip?')" /> 
   				
				    <xsl:copy>
				      <xsl:apply-templates select="@*|node()" /> <!--  revert to normal mode -->
				    </xsl:copy>
   				</xsl:otherwise>
  			</xsl:choose>    		
    
    
    </xsl:template>

	<!-- +++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->
	<!-- ++++++ TABLES +++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->
	<!-- +++++++ - deleted  ++++++++++++++++++++++++++++++++++++++++++++++++++ -->
	<!-- +++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->

	<!-- A row diffx deletes or inserts in a table it matched (the table in both documents) is marked as in a table
	     deleted or inserted whole (the rules below, a row holding content of the other document among them); a
	     cell it deletes in a row it matched stays a cell, its content marked deleted.  Until 17.3.8 such a row or cell
	     lost its element (the generic templates): its paragraphs were written straight into the table or the row,
	     which JAXB drops, so the older document's text was lost from the redline; and an inserted row was unmarked,
	     so that rejecting the changes kept it. -->
	<xsl:template match="w:tbl[not(@dfx:delete or @dfx:insert)]/w:tr[@dfx:delete]" priority="3">
		<xsl:apply-templates select="." mode="deleted-table"/>
	</xsl:template>
	<xsl:template match="w:tbl[not(@dfx:delete or @dfx:insert)]/w:tr[@dfx:insert]" priority="3">
		<xsl:apply-templates select="." mode="inserted-table"/>
	</xsl:template>
	<!-- A cell deleted or inserted in a row in both documents (a column deleted or inserted, a cell merged or split;
	     CR-096 section 3.3) is marked so, w:cellDel or w:cellIns last in its properties, as Word marks it, and its
	     content is marked deleted or inserted.  Until 17.3.8 a deleted one was only its content marked deleted, so
	     that accepting the changes left an empty cell, and an inserted one wasn't marked as a cell. -->
	<xsl:template match="w:tr[not(@dfx:delete or @dfx:insert)]/w:tc[@dfx:delete]" priority="3">
		<w:tc>
			<w:tcPr>
				<xsl:apply-templates select="w:tcPr/*[not(self::w:cellIns or self::w:cellDel or self::w:cellMerge or self::w:tcPrChange)]" mode="deleted-table"/>
				<w:cellDel w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}"/>
			</w:tcPr>
			<xsl:apply-templates select="node()[not(self::w:tcPr)]"/>
		</w:tc>
	</xsl:template>
	<xsl:template match="w:tr[not(@dfx:delete or @dfx:insert)]/w:tc[@dfx:insert]" priority="3">
		<w:tc>
			<w:tcPr>
				<xsl:apply-templates select="w:tcPr/*[not(self::w:cellIns or self::w:cellDel or self::w:cellMerge or self::w:tcPrChange)]" mode="inserted-table"/>
				<w:cellIns w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}"/>
			</w:tcPr>
			<xsl:apply-templates select="node()[not(self::w:tcPr)]"/>
		</w:tc>
	</xsl:template>

	<!-- A paired table's, row's or cell's properties, or a paired table's grid, holding the older's (Docx4jDriver's
	     writeProperties writes them deleted, last): written as w:tblPrChange, w:trPrChange, w:tcPrChange or
	     w:tblGridChange, as Word records them, so that rejecting the changes restores the older ones. -->
	<xsl:template match="w:tcPr[not(@dfx:delete or @dfx:insert)]/w:tcPr[@dfx:delete]" priority="4">
		<w:tcPrChange w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
			<w:tcPr>
				<xsl:apply-templates select="*[not(self::w:cellIns or self::w:cellDel or self::w:cellMerge or self::w:tcPrChange)]" mode="deleted-table"/>
			</w:tcPr>
		</w:tcPrChange>
	</xsl:template>
	<xsl:template match="w:tblPr[not(@dfx:delete or @dfx:insert)]/w:tblPr[@dfx:delete]" priority="4">
		<w:tblPrChange w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
			<w:tblPr>
				<xsl:apply-templates select="*[not(self::w:tblPrChange)]" mode="deleted-table"/>
			</w:tblPr>
		</w:tblPrChange>
	</xsl:template>
	<xsl:template match="w:trPr[not(@dfx:delete or @dfx:insert)]/w:trPr[@dfx:delete]" priority="4">
		<w:trPrChange w:id="{java:org.docx4j.diff.Differencer.getId()}" w:author="{$author}" w:date="{$date}">
			<w:trPr>
				<xsl:apply-templates select="*[not(self::w:ins or self::w:del or self::w:trPrChange)]" mode="deleted-table"/>
			</w:trPr>
		</w:trPrChange>
	</xsl:template>
	<xsl:template match="w:tblGrid[not(@dfx:delete or @dfx:insert)]/w:tblGrid[@dfx:delete]" priority="4">
		<w:tblGridChange w:id="{java:org.docx4j.diff.Differencer.getId()}">
			<w:tblGrid>
				<xsl:apply-templates select="w:gridCol" mode="deleted-table"/>
			</w:tblGrid>
		</w:tblGridChange>
	</xsl:template>

	<!-- The grid of a table in both documents one of whose rows has a cell deleted, where a row of the redline is wider
	     than the grid (a column deleted: the cell beside it can't span fewer columns): laid out along the widest row in
	     both documents (a row deleted or inserted whole fits its own document's grid),
	     each of its cells taking the grid's next columns, a deleted cell columns of its own, as wide as it was; and, if
	     the grid is otherwise the same as the older's, the older's recorded, so that rejecting the changes restores it.
	     Word's grid likewise keeps a deleted column while its deletion is tracked (CR-096 section 3.3). -->
	<xsl:template match="w:tbl[not(@dfx:delete or @dfx:insert)][w:tr[not(@dfx:delete or @dfx:insert)]/w:tc[@dfx:delete]]/w:tblGrid[not(@dfx:delete or @dfx:insert)]" priority="3">
		<xsl:variable name="widestId">
			<xsl:for-each select="../w:tr[not(@dfx:delete or @dfx:insert)]">
				<xsl:sort select="count(w:tc) - count(w:tc/w:tcPr/w:gridSpan) + sum(w:tc/w:tcPr/w:gridSpan/@w:val) + sum(w:tc/w:tcPr/w:gridSpan/@del:val) + sum(w:trPr/w:gridBefore/@w:val) + sum(w:trPr/w:gridAfter/@w:val)" data-type="number" order="descending"/>
				<xsl:if test="position() = 1"><xsl:value-of select="generate-id()"/></xsl:if>
			</xsl:for-each>
		</xsl:variable>
		<xsl:variable name="row" select="../w:tr[not(@dfx:delete or @dfx:insert)][generate-id() = $widestId]"/>
		<xsl:variable name="widest" select="count($row/w:tc) - count($row/w:tc/w:tcPr/w:gridSpan) + sum($row/w:tc/w:tcPr/w:gridSpan/@w:val) + sum($row/w:tc/w:tcPr/w:gridSpan/@del:val) + sum($row/w:trPr/w:gridBefore/@w:val) + sum($row/w:trPr/w:gridAfter/@w:val)"/>
		<xsl:copy>
			<xsl:apply-templates select="@*"/>
			<xsl:choose>
				<xsl:when test="$widest &gt; count(w:gridCol)">
					<xsl:variable name="before" select="sum($row/w:trPr/w:gridBefore/@w:val)"/>
					<xsl:apply-templates select="w:gridCol[position() &lt;= $before]"/>
					<xsl:call-template name="unionCols">
						<xsl:with-param name="cells" select="$row/w:tc"/>
						<xsl:with-param name="i" select="1"/>
						<xsl:with-param name="k" select="$before"/>
						<xsl:with-param name="cols" select="w:gridCol"/>
					</xsl:call-template>
					<xsl:if test="not(w:tblGrid[@dfx:delete])">
						<w:tblGridChange w:id="{java:org.docx4j.diff.Differencer.getId()}">
							<w:tblGrid><xsl:apply-templates select="w:gridCol"/></w:tblGrid>
						</w:tblGridChange>
					</xsl:if>
				</xsl:when>
				<xsl:otherwise>
					<xsl:apply-templates select="w:gridCol"/>
				</xsl:otherwise>
			</xsl:choose>
			<xsl:apply-templates select="node()[not(self::w:gridCol)]"/>
		</xsl:copy>
	</xsl:template>
	<!-- The grid's columns along a row from its i-th cell, k of the grid's columns taken so far -->
	<xsl:template name="unionCols">
		<xsl:param name="cells"/>
		<xsl:param name="i"/>
		<xsl:param name="k"/>
		<xsl:param name="cols"/>
		<xsl:choose>
			<xsl:when test="$i &lt;= count($cells)">
				<xsl:variable name="tc" select="$cells[$i]"/>
				<xsl:variable name="spanAttr" select="$tc/w:tcPr/w:gridSpan/@w:val | $tc/w:tcPr/w:gridSpan/@del:val"/>
				<xsl:variable name="span">
					<xsl:choose>
						<xsl:when test="$spanAttr"><xsl:value-of select="$spanAttr"/></xsl:when>
						<xsl:otherwise>1</xsl:otherwise>
					</xsl:choose>
				</xsl:variable>
				<xsl:choose>
					<xsl:when test="$tc/@dfx:delete">
						<xsl:call-template name="gridCols">
							<xsl:with-param name="n" select="number($span)"/>
							<xsl:with-param name="width">
								<xsl:choose>
									<xsl:when test="$tc/w:tcPr/w:tcW/@del:w and $tc/w:tcPr/w:tcW/@del:type = 'dxa'"><xsl:value-of select="floor($tc/w:tcPr/w:tcW/@del:w div number($span))"/></xsl:when>
									<xsl:otherwise><xsl:value-of select="$cols[last()]/@w:w"/></xsl:otherwise>
								</xsl:choose>
							</xsl:with-param>
						</xsl:call-template>
						<xsl:call-template name="unionCols">
							<xsl:with-param name="cells" select="$cells"/>
							<xsl:with-param name="i" select="$i + 1"/>
							<xsl:with-param name="k" select="$k"/>
							<xsl:with-param name="cols" select="$cols"/>
						</xsl:call-template>
					</xsl:when>
					<xsl:otherwise>
						<xsl:apply-templates select="$cols[position() &gt; $k and position() &lt;= $k + number($span)]"/>
						<xsl:call-template name="unionCols">
							<xsl:with-param name="cells" select="$cells"/>
							<xsl:with-param name="i" select="$i + 1"/>
							<xsl:with-param name="k" select="$k + number($span)"/>
							<xsl:with-param name="cols" select="$cols"/>
						</xsl:call-template>
					</xsl:otherwise>
				</xsl:choose>
			</xsl:when>
			<xsl:otherwise>
				<xsl:apply-templates select="$cols[position() &gt; $k]"/>
			</xsl:otherwise>
		</xsl:choose>
	</xsl:template>
	<xsl:template name="gridCols">
		<xsl:param name="n"/>
		<xsl:param name="width"/>
		<xsl:if test="$n &gt; 0">
			<w:gridCol w:w="{$width}"/>
			<xsl:call-template name="gridCols">
				<xsl:with-param name="n" select="$n - 1"/>
				<xsl:with-param name="width" select="$width"/>
			</xsl:call-template>
		</xsl:if>
	</xsl:template>

	<xsl:template match="w:tbl[@dfx:delete]">
		<!-- Handled at tr level -->
		<w:tbl>
			<xsl:apply-templates mode="deleted-table"/>
		</w:tbl>
	</xsl:template>

	<!--  drop @dfx:delete -->
	<xsl:template match="@dfx:delete" priority="5" mode="deleted-table" />

	<xsl:template match="@*|node()" mode="deleted-table">
		<xsl:copy>
			<xsl:apply-templates select="@*|node()" mode="deleted-table" />
		</xsl:copy>
	</xsl:template>

	<xsl:template match="@del:*" priority="5" mode="deleted-table">
		<xsl:attribute name="{local-name(.)}" namespace="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
				<xsl:value-of select="." />
			</xsl:attribute>
	</xsl:template>
		    
	<!--  handle case of no w:trPr  -->	    
	<!-- A row diffx marks deleted may hold content it aligned from the newer document (an insertion): such a
	     row is not marked deleted, its deletions and insertions marked run by run.  Word refused a deleted row
	     holding w:ins (until 17.3.8 it was written so), and its insertions would have gone with the row. -->
	<xsl:template match="w:tr[@dfx:delete][descendant::dfx:ins or descendant::ins or descendant::*[@dfx:insert]]" mode="deleted-table" priority="2">
	<w:tr>
		<xsl:apply-templates mode="deleted-table"/>
	</w:tr>
	</xsl:template>

	<xsl:template match="w:trPr[@dfx:delete][ancestor::w:tr[1][descendant::dfx:ins or descendant::ins or descendant::*[@dfx:insert]]]" mode="deleted-table" priority="2">
		<w:trPr>
			<xsl:apply-templates mode="deleted-table"/>
		</w:trPr>
	</xsl:template>

	<xsl:template match="w:tr[@dfx:delete]" mode="deleted-table">
	<w:tr>
		<xsl:choose>
			<xsl:when test="count(w:trPr)=0">
				<w:trPr>
					<xsl:variable name="id"
						select="java:org.docx4j.diff.Differencer.getId()" />
					<w:del w:id="{$id}" w:author="{$author}" w:date="{$date}" />  <!-- w:date is optional -->
				</w:trPr>
				<xsl:apply-templates mode="deleted-table"/>				
			</xsl:when>
			<xsl:otherwise>
				<xsl:apply-templates mode="deleted-table"/>
			</xsl:otherwise>
		</xsl:choose>
	</w:tr>
	</xsl:template>
	
	<!--  existing w:trPr  -->	    
	<xsl:template match="w:trPr[@dfx:delete]" mode="deleted-table">

			<xsl:variable name="id" 
							select="java:org.docx4j.diff.Differencer.getId()" />
	
			<w:trPr>
				<xsl:apply-templates mode="deleted-table"/>
				
			    <w:del w:id="{$id}" w:author="{$author}" w:date="{$date}" />  <!--  w:date is optional -->
		    </w:trPr>		

	</xsl:template>
	
	<xsl:template match="w:tc[@dfx:delete]"  mode="deleted-table">
		<w:tc>
			<xsl:apply-templates /> <!--  normal mode, for w:p etc -->
		</w:tc>
	</xsl:template>
	
	<xsl:template match="w:tcPr[@dfx:delete]"> <!--  normal mode -->
		<w:tcPr>
			<xsl:apply-templates  mode="deleted-table" /> <!--  swap mode -->
		</w:tcPr>
	</xsl:template>
	
	<!-- +++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->
	<!-- ++++++ TABLES +++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->
	<!-- +++++++ - inserted  ++++++++++++++++++++++++++++++++++++++++++++++++++ -->
	<!-- +++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->

	<xsl:template match="w:tbl[@dfx:insert]">
		<!-- Handled at tr level -->
		<w:tbl>
			<xsl:apply-templates mode="inserted-table"/>
		</w:tbl>
	</xsl:template>

	<!--  drop @dfx:delete -->
	<xsl:template match="@dfx:insert" priority="5" mode="inserted-table" />

	<xsl:template match="@*|node()" mode="inserted-table">
		<xsl:copy>
			<xsl:apply-templates select="@*|node()" mode="inserted-table" />
		</xsl:copy>
	</xsl:template>

	<xsl:template match="@ins:*" priority="5" mode="inserted-table" />
		    
	<!-- A row diffx marks inserted may hold content it aligned from the older document (a deletion; a paragraph of
	     the older document it put in the newer's new table): such a row is not marked inserted, its insertions and
	     deletions marked run by run.  Until 17.3.8 it was, and rejecting the changes took the older document's text
	     with the row.  (The mirror of the deleted row holding an insertion.) -->
	<xsl:template match="w:tr[@dfx:insert][descendant::dfx:del or descendant::del or descendant::*[@dfx:delete]]" mode="inserted-table" priority="2">
	<w:tr>
		<xsl:apply-templates mode="inserted-table"/>
	</w:tr>
	</xsl:template>

	<xsl:template match="w:trPr[@dfx:insert][ancestor::w:tr[1][descendant::dfx:del or descendant::del or descendant::*[@dfx:delete]]]" mode="inserted-table" priority="2">
		<w:trPr>
			<xsl:apply-templates mode="inserted-table"/>
		</w:trPr>
	</xsl:template>

	<!--  handle case of no w:trPr  -->	    
	<xsl:template match="w:tr[@dfx:insert]" mode="inserted-table">
	<w:tr>
		<xsl:choose>
			<xsl:when test="count(w:trPr)=0">
				<w:trPr>
					<xsl:variable name="id"
						select="java:org.docx4j.diff.Differencer.getId()" />
					<w:ins w:id="{$id}" w:author="{$author}" w:date="{$date}" />  <!-- w:date is optional -->
				</w:trPr>
				<xsl:apply-templates mode="inserted-table"/>				
			</xsl:when>
			<xsl:otherwise>
				<xsl:apply-templates mode="inserted-table"/>
			</xsl:otherwise>
		</xsl:choose>
	</w:tr>
	</xsl:template>
	
	<!--  existing w:trPr  -->	    
	<xsl:template match="w:trPr[@dfx:insert]" mode="inserted-table">

			<xsl:variable name="id" 
							select="java:org.docx4j.diff.Differencer.getId()" />
	
			<w:trPr>
				<xsl:apply-templates mode="inserted-table"/>
				
			    <w:ins w:id="{$id}" w:author="{$author}" w:date="{$date}" />  <!--  w:date is optional -->
		    </w:trPr>		

	</xsl:template>
	
	<xsl:template match="w:tc[@dfx:insert]"  mode="inserted-table">
		<w:tc>
			<xsl:apply-templates /> <!--  normal mode, for w:p etc -->
		</w:tc>
	</xsl:template>
	
	<xsl:template match="w:tcPr[@dfx:insert]"> <!--  normal mode -->
		<w:tcPr>
			<xsl:apply-templates  mode="inserted-table" /> <!--  swap mode -->
		</w:tcPr>
	</xsl:template>
	


</xsl:stylesheet>