
<xsl:stylesheet xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
    xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
    xmlns:o="urn:schemas-microsoft-com:office:office"
    xmlns:v="urn:schemas-microsoft-com:vml"
    xmlns:WX="http://schemas.microsoft.com/office/word/2003/auxHint"
    xmlns:aml="http://schemas.microsoft.com/aml/2001/core"
    xmlns:w10="urn:schemas-microsoft-com:office:word"
	xmlns:pkg="http://schemas.microsoft.com/office/2006/xmlPackage"		    
	xmlns:java="http://xml.apache.org/xalan/java" 
	xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
	xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
	xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"
	xmlns:wps="http://schemas.microsoft.com/office/word/2010/wordprocessingShape"
	xmlns:wpg="http://schemas.microsoft.com/office/word/2010/wordprocessingGroup"
	xmlns:wpc="http://schemas.microsoft.com/office/word/2010/wordprocessingCanvas"
	xmlns:lc="http://schemas.openxmlformats.org/drawingml/2006/lockedCanvas"
	xmlns:dgm="http://schemas.openxmlformats.org/drawingml/2006/diagram"
	xmlns:fo="http://www.w3.org/1999/XSL/Format"
    xmlns:mc="http://schemas.openxmlformats.org/markup-compatibility/2006"
	xmlns:xlink="http://www.w3.org/1999/xlink"
	xmlns:fox="http://xmlgraphics.apache.org/fop/extensions"
	xmlns:m="http://schemas.openxmlformats.org/officeDocument/2006/math"
    version="1.0"
        exclude-result-prefixes="java w a o v WX aml w10 pkg wp pic wps wpg wpc lc dgm r m">

  <!-- xmlns:xlink above is deliberate, and must not be added to
       exclude-result-prefixes: it puts the declaration on fo:root, which is what
       keeps a metafile picture's SVG well-formed.  Batik writes an embedded bitmap
       as <image xlink:href="data:..."> and reads back only that attribute, and Xalan
       drops the SVG's own xmlns:xlink when copy-of brings it in here.  CR-011.

       xmlns:fox is deliberate for the same reason: RunFontSelector puts
       fox:gsub-features on a run's fo:inline (where the FO renderer has the hook, as
       the docx4j FO renderer 2.11-docx4j.2 does), and Xalan drops its declaration when
       copy-of brings the inline in.  Without it on fo:root the FO did not parse, so
       WordLayoutFixups was skipped and FOP was handed its hint attributes: PDF output
       through this pathway failed outright in 17.3.0.  @since 17.3.1 -->

  <!-- 
    Copyright 200?-2012, Plutext Pty Ltd.
    
    This file is part of docx4j.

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
        

<!-- =======================================

	 This is an XSLT to convert WordML2FO.
	 
	 I'm not aware of any more complete
	 open source offering.
	 
	 (  RenderX have their 
	    http://www.renderx.com/tools/word2fo.html
	    but the licence is restrictive,
	    and the 20070227 version is directed at
	    Word 2003 WordML.
	    
	    Some users of docx4j might wish to 
	    modify that to meet their personal 
	    needs.
	    
	    However, the docx4j distribution
	    needs an independent open source implementation. )
	    
	 This xslt relies on docx4j to tell it what
	 formatting values apply to a paragraph or run.
	 ie instead of trying to follow inheritance
	 hierarchies using xslt, an extension function
	 is called to do the work.
	 
	 Because of this, this stylesheet is of 
	 limited use to other projects :-( 

     ======================================= 
     
     TODO:  cross references.
     
     -->
        
        <!--  Note definition of xmlns:r is different 
              from the definition in an _rels file
              (where it is http://schemas.openxmlformats.org/package/2006/relationships)  -->


<xsl:output method="xml" encoding="utf-8" omit-xml-declaration="no" indent="no" />
<!--  indent="no" gives a better result for things like subscripts, because it stops
      the user-agent from replacing a carriage return in the XSL FO with a space in the output. -->


<xsl:param name="conversionContext"/> <!-- select="'passed in'"-->	
   
<!-- Used in extension function for mapping fonts --> 		
<xsl:param name="substituterInstance"/> <!-- select="'passed in'"-->	
<xsl:param name="fontFamilyStack"/> <!-- select="'passed in'"-->
	
<xsl:param name="docxWikiMenu"/>		
<xsl:param name="docID"/>



<xsl:template name="pretty-print-block">
  <xsl:text>
  
  </xsl:text>
</xsl:template>

<!--  Not used, if we just pass in document.xml
<xsl:template match="/pkg:package">

	<xsl:apply-templates select="pkg:part/pkg:xmlData/w:document"/>

  </xsl:template>

  <xsl:template match="w:document">
  
  -->
  
  
  <xsl:template match="sections">
  
		<xsl:variable name="logging" 
			select="java:org.docx4j.convert.out.common.XsltCommonFunctions.logInfo($conversionContext, '/pkg:package')" />

		<fo:root>

		  	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.getLayoutMasterSetFragment( 
		  		$conversionContext)" />
		  	<!--  creates something like
		  	
					  <layout-master-set xmlns="http://www.w3.org/1999/XSL/Format">
					    <simple-page-master master-name="s1-firstpage" margin-bottom="10mm" margin-left="10mm" margin-right="10mm" margin-top="10mm" page-height="297mm" page-width="210mm">
					    </simple-page-master>
					    :
					    <page-sequence-master master-name="s1">
					      <repeatable-page-master-alternatives>
					        <conditional-page-master-reference master-reference="s1-firstpage" page-position="first"/>
					        <conditional-page-master-reference master-reference="s1-evenpage" odd-or-even="even"/>
					        <conditional-page-master-reference master-reference="s1-oddpage" odd-or-even="odd"/>
					      </repeatable-page-master-alternatives>
					    </page-sequence-master>
					    <page-sequence-master master-name="s2">
					      <repeatable-page-master-alternatives>
					        <conditional-page-master-reference master-reference="s2-simple"/>
					      </repeatable-page-master-alternatives>
					    </page-sequence-master>
					  </layout-master-set>
		  	
		  	 -->	
	  		
	  		<xsl:apply-templates select="section"/>

		</fo:root>
  </xsl:template>


	<xsl:template match="section">
			<xsl:variable name="dummy"
				select="java:org.docx4j.convert.out.common.XsltCommonFunctions.moveNextSection($conversionContext)" />

			<xsl:variable name="pageNumberFormat" 
				select="java:org.docx4j.convert.out.fo.XsltFOFunctions.getPageNumberFormat($conversionContext)" />
	
			<!-- start page-sequence
				here comes the text (contained in flow objects)
				the page-sequence can contain different fo:flows
				the attribute value of master-name refers to the page layout
				which is to be used to layout the text contained in this
				page-sequence-->
				
			<xsl:variable name="pageCountVal" 
				select="java:org.docx4j.convert.out.fo.XsltFOFunctions.getForcePageCount($conversionContext)"/>
				
				
			<fo:page-sequence master-reference="{@name}" format="{$pageNumberFormat}" id="section_{@name}" force-page-count="{$pageCountVal}">
				<!-- the restart, or the parity an oddPage / evenPage section starts on (17.3.1) -->
				<xsl:variable name="initialPageNumber"
					select="java:org.docx4j.convert.out.fo.XsltFOFunctions.initialPageNumber($conversionContext)"/>
				<xsl:if test="string-length($initialPageNumber) &gt; 0">
					<xsl:attribute name="initial-page-number"><xsl:value-of select="$initialPageNumber"/></xsl:attribute>
				</xsl:if>

				<!--  First Page Header -->
				<xsl:if
					test="java:org.docx4j.convert.out.common.XsltCommonFunctions.hasFirstHeader($conversionContext)">
					
					<xsl:variable name="partname" 
						select="java:org.docx4j.convert.out.common.XsltCommonFunctions.inFirstHeader($conversionContext)" />
					
					<fo:static-content
						flow-name="xsl-region-before-firstpage">

						<xsl:apply-templates
							select="java:org.docx4j.convert.out.common.XsltCommonFunctions.getFirstHeader($conversionContext)" />

					</fo:static-content>
				</xsl:if>
				
				<!--  First Page Footer -->
				<xsl:if
					test="java:org.docx4j.convert.out.common.XsltCommonFunctions.hasFirstFooter($conversionContext)">

					<xsl:variable name="partname" 
						select="java:org.docx4j.convert.out.common.XsltCommonFunctions.inFirstFooter($conversionContext)" />

					<fo:static-content
						flow-name="xsl-region-after-firstpage">
						<xsl:apply-templates
							select="java:org.docx4j.convert.out.common.XsltCommonFunctions.getFirstFooter($conversionContext)" />
					</fo:static-content>
				</xsl:if>

				<!--  Default/Odd Page Header -->
				<xsl:if
					test="java:org.docx4j.convert.out.common.XsltCommonFunctions.hasDefaultHeader($conversionContext)">
					
					<xsl:variable name="partname" 
						select="java:org.docx4j.convert.out.common.XsltCommonFunctions.inDefaultHeader($conversionContext)" />
					
					<fo:static-content
						flow-name="xsl-region-before-default">
						<xsl:apply-templates
							select="java:org.docx4j.convert.out.common.XsltCommonFunctions.getDefaultHeader($conversionContext)" />
					</fo:static-content>
				</xsl:if>

				<!--  Default/Odd Page Footer -->
				<xsl:if
					test="java:org.docx4j.convert.out.common.XsltCommonFunctions.hasDefaultFooter($conversionContext)">
					
					<xsl:variable name="partname" 
						select="java:org.docx4j.convert.out.common.XsltCommonFunctions.inDefaultFooter($conversionContext)" />
					
					<fo:static-content
						flow-name="xsl-region-after-default">
						<xsl:apply-templates
							select="java:org.docx4j.convert.out.common.XsltCommonFunctions.getDefaultFooter($conversionContext)" />
					</fo:static-content>
				</xsl:if>
							
				<!--  Footnotes Part -->
				<xsl:if
					test="java:org.docx4j.convert.out.common.XsltCommonFunctions.hasFootnotesPart($conversionContext)">
					<fo:static-content flow-name="xsl-footnote-separator">
						<!-- Word's separator: a 2in rule in a line of the separator note's font -->
						<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.footnoteSeparator($conversionContext)" />
					  </fo:static-content>				
				</xsl:if>
				
				<!--  Even Page Header -->
				<xsl:if
					test="java:org.docx4j.convert.out.common.XsltCommonFunctions.hasEvenHeader($conversionContext)">
					
					<xsl:variable name="partname" 
						select="java:org.docx4j.convert.out.common.XsltCommonFunctions.inEvenHeader($conversionContext)" />
					
					<fo:static-content
						flow-name="xsl-region-before-evenpage">
						<xsl:apply-templates
							select="java:org.docx4j.convert.out.common.XsltCommonFunctions.getEvenHeader($conversionContext)" />
					</fo:static-content>
				</xsl:if>
				
				<!--  Even Page Footer -->
				<xsl:if
					test="java:org.docx4j.convert.out.common.XsltCommonFunctions.hasEvenFooter($conversionContext)">
					
					<xsl:variable name="partname" 
						select="java:org.docx4j.convert.out.common.XsltCommonFunctions.inEvenFooter($conversionContext)" />
					
					<fo:static-content
						flow-name="xsl-region-after-evenpage">
						<xsl:apply-templates
							select="java:org.docx4j.convert.out.common.XsltCommonFunctions.getEvenFooter($conversionContext)" />
					</fo:static-content>
				</xsl:if>

				<!-- the merged parts' own headers and footers (CR-031 phase 3) -->
				<xsl:call-template name="part-static-content">
					<xsl:with-param name="i" select="1"/>
					<xsl:with-param name="n" select="java:org.docx4j.convert.out.fo.XsltFOFunctions.partStaticContentCount($conversionContext)"/>
				</xsl:call-template>

				<!-- the section's page border, in the side regions its page masters have for it (CR-101, PageBorders) -->
				<xsl:copy-of select="java:org.docx4j.convert.out.fo.PageBorders.staticContent($conversionContext)" />

				<!-- start fo:flow
					each flow is targeted
					at one (and only one) of the following:
					xsl-region-body (usually: normal text)
					xsl-region-before (usually: header)
					xsl-region-after  (usually: footer)
					xsl-region-start  (usually: left margin)
					xsl-region-end    (usually: right margin)
					['usually' applies here to languages with left-right and top-down
					writing direction like English]
					in this case there is only one target: xsl-region-body
				-->
				<fo:flow flow-name="xsl-region-body">
					<!-- the space-after of the section's unrendered empty break paragraph, for
					     WordLayoutFixups.retainSpaceBeforeAtFlowStart (17.3.1) -->
					<xsl:variable name="markAfter"
						select="java:org.docx4j.convert.out.fo.XsltFOFunctions.sectionMarkSpaceAfter($conversionContext)" />
					<xsl:if test="string-length($markAfter) &gt; 0">
						<xsl:attribute name="docx4j-mark-after"><xsl:value-of select="$markAfter"/></xsl:attribute>
					</xsl:if>

					<xsl:variable name="partname" 
						select="java:org.docx4j.convert.out.common.XsltCommonFunctions.setCurrentPartMainDocument($conversionContext)" />

					<!--  Info 
					<xsl:copy-of 
						select="java:org.docx4j.convert.out.common.XsltCommonFunctions.message($conversionContext, 'TO HIDE THESE MESSAGES, TURN OFF log4j debug level logging for org.docx4j.convert.out.Converter ' )" />  	  		
 -->
					<!--<xsl:apply-templates select="w:body/*" />-->
					<xsl:apply-templates select="*" />

				  	<xsl:call-template name="pretty-print-block"/>

					<xsl:if
						test="java:org.docx4j.convert.out.fo.XsltFOFunctions.endnotesHere($conversionContext)">
						
						<!-- built in XsltFOFunctions, so the visitor pathway writes the same one -->
						<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.endnotesHeading($conversionContext)" />
						
						<!-- the endnotes part current while they are converted (17.3.7) -->
						<xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.enterEndnotesPart($conversionContext)"/>
						<xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.enterNote($conversionContext)"/>
						<xsl:apply-templates
								select="java:org.docx4j.convert.out.common.XsltCommonFunctions.getEndnotes($conversionContext)" />
						<xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.exitNote($conversionContext)"/>
						<xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.exitPart($conversionContext)"/>
					</xsl:if>

				  	<xsl:call-template name="pretty-print-block"/>

				</fo:flow><!-- closes the flow element-->
			</fo:page-sequence><!-- closes the page-sequence -->

			<!-- end: defines page layout -->
	
	
	</xsl:template>

  <!--  the extension functions fetch these
        for processing -->
  <xsl:template match="w:hdr|w:ftr">
  	<xsl:apply-templates/>
  </xsl:template>

  <!-- each paragraph is encapsulated in a block element
       the attributes of the block define
       font-family and size, line-height etc. -->
  <xsl:template match="w:p">
  
<!--     	<xsl:call-template name="pretty-print-block"/>   -->
  
 			<!--  Invoke an extension function, so we can use
 			      docx4j to populate the fo:block -->
 		
		<xsl:variable name="childResults">
			<xsl:apply-templates/>
			<!-- a range's end between this paragraph's cell and the next ends on its last line (CR-100; the visitor
			     writes the same, CommentMarkers.endsAfterCell) -->
			<xsl:if test="parent::w:tc and not(following-sibling::w:p or following-sibling::w:tbl or following-sibling::w:sdt)
					and ../following-sibling::w:commentRangeEnd
					and java:org.docx4j.convert.out.fo.comments.CommentMarkers.active($conversionContext)">
				<xsl:variable name="cell" select="generate-id(..)" />
				<xsl:for-each select="../following-sibling::w:commentRangeEnd[generate-id(preceding-sibling::w:tc[1]) = $cell]">
					<xsl:variable name="markerId" select="java:org.docx4j.convert.out.fo.comments.CommentMarkers.markerId($conversionContext, .)" />
					<xsl:if test="string-length($markerId) &gt; 0">
						<fo:wrapper xmlns:docx4j="http://docx4j.org/fop/word-layout" id="{$markerId}" docx4j:anchor="true" />
					</xsl:if>
				</xsl:for-each>
			</xsl:if>
		</xsl:variable>

		<xsl:variable name="pPrNode" select="w:pPr" />
		<xsl:variable name="pStyleVal" select="string( w:pPr/w:pStyle/@w:val )" />
		
<!-- Uncomment to provide hints as to where in the docx processing is up to.. 		
		<xsl:variable name="logging" 
			select="java:org.docx4j.convert.out.common.XsltCommonFunctions.logInfo($conversionContext, string($childResults))" />
	 -->		

		<!-- the last paragraph of a table cell, a block-level content control round it or not:
		     it keeps its line though wholly hidden (HiddenText.endsCell says the same in Java) -->
		<xsl:variable name="endsCell" select="boolean((parent::w:tc and not(following-sibling::w:p or following-sibling::w:tbl or following-sibling::w:sdt))
						or (parent::w:sdtContent/parent::w:sdt/parent::w:tc
							and not(following-sibling::w:p or following-sibling::w:tbl or following-sibling::w:sdt)
							and not(../../following-sibling::w:p or ../../following-sibling::w:tbl or ../../following-sibling::w:sdt)))" />

	  	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createBlockForPPr( 
  			$conversionContext, $pPrNode, $pStyleVal, $childResults, $endsCell)" />

		
  </xsl:template>

  <xsl:template match="w:pPr | w:rPr" /> <!--  handle via extension function -->

  <xsl:template match="w:r">
  
  	<xsl:choose>
  		<xsl:when test="java:org.docx4j.convert.out.common.XsltCommonFunctions.isInComplexFieldDefinition($conversionContext)" >
  			<!-- in a field, so ignore, unless this run contains fldChar -->
		  	<xsl:if test="w:fldChar"><xsl:apply-templates/></xsl:if>
  			
  		</xsl:when>
  		<xsl:otherwise>
  		
		  	<xsl:choose>
  				<xsl:when test="w:rPr">
		  			<!--  Invoke an extension function, so we can use
  					      docx4j to populate the fo:block -->
  		
					<xsl:variable name="childResults">
						<xsl:apply-templates/>
					</xsl:variable>
			
					<!-- the run's own paragraph, also for a run in a w:hyperlink, w:smartTag, w:ins or an
					     inline sdt (until 17.3.3 ../w:pPr, which found none there, so such a run was
					     resolved without its paragraph style) -->
					<xsl:variable name="pPrNode" select="ancestor::w:p[1]/w:pPr" />   	
					<xsl:variable name="rPrNode" select="w:rPr" />  	
	
				  	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createBlockForRPr( 
				  		$conversionContext, $pPrNode, $rPrNode, $childResults)" />
	  		
			  	</xsl:when>
	  			<!-- a run with no w:rPr can be hidden by its paragraph's style, or the document defaults (17.3.7) -->
	  			<xsl:when test="java:org.docx4j.convert.out.common.XsltCommonFunctions.isHiddenRunWithoutRPr(
	  					$conversionContext, ancestor::w:p[1]/w:pPr)" />
	  			<xsl:otherwise>
		        	<xsl:apply-templates/>
	  			</xsl:otherwise>
			  </xsl:choose>					
  		
  		</xsl:otherwise>
  		
  	</xsl:choose>
    	
		
  </xsl:template>

	<xsl:template match="w:t[parent::w:r]">
	
		<xsl:variable name="pPrNode" select="../../w:pPr" />  	
		<xsl:variable name="rPrNode" select="../w:rPr" />  	
		<xsl:variable name="textNode" select="." />  	
	
		<xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.fontSelector( 
		  		$conversionContext, $pPrNode, $rPrNode, $textNode)" />
				
	</xsl:template>

  <xsl:template match="w:t[not(parent::w:r)]">  	
  	<xsl:value-of select="."/>
  </xsl:template>
  
  <xsl:template match="w:ins">
  	<fo:inline color="blue"
  			   text-decoration="underline">
  		<xsl:apply-templates/>
  	</fo:inline>
  </xsl:template>  	

  <xsl:template match="w:del">
  		<xsl:apply-templates/>
  </xsl:template>  	

  <xsl:template match="w:delText">
  	<!-- red, or the run's own colour (inherit) where the marks are drawn by author: CR-100 phase 7 -->
  	<fo:inline color="{java:org.docx4j.convert.out.fo.comments.ChangeBars.deletedColour($conversionContext)}"
  				text-decoration="line-through">
  		<!-- struck through and red, and otherwise as a w:t of its run (its font, caps, no ligatures);
  		     until 17.3.9 its text as it stood, which took the block's font -->
  		<xsl:choose>
  			<xsl:when test="parent::w:r">
				<xsl:variable name="pPrNode" select="ancestor::w:p[1]/w:pPr" />
				<xsl:variable name="rPrNode" select="../w:rPr" />
				<xsl:variable name="textNode" select="." />
				<xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.fontSelectorForDeletedText(
				  		$conversionContext, $pPrNode, $rPrNode, $textNode)" />
  			</xsl:when>
  			<xsl:otherwise>
		  		<xsl:apply-templates/>
  			</xsl:otherwise>
  		</xsl:choose>
  	</fo:inline>
  </xsl:template>  	
  
  <!-- The static content of the current page-sequence's merged parts whose headers and footers
       are their own, under the region names their masters have (LayoutMasterSetBuilder.addPartMasters;
       the visitor pathway: FOExporterVisitorDelegate.appendSectionHeader).  CR-031 phase 3. -->
  <xsl:template name="part-static-content">
	<xsl:param name="i"/>
	<xsl:param name="n"/>
	<xsl:if test="$i &lt;= $n">
		<xsl:call-template name="part-region"><xsl:with-param name="i" select="$i"/><xsl:with-param name="kind" select="'before-firstpage'"/></xsl:call-template>
		<xsl:call-template name="part-region"><xsl:with-param name="i" select="$i"/><xsl:with-param name="kind" select="'after-firstpage'"/></xsl:call-template>
		<xsl:call-template name="part-region"><xsl:with-param name="i" select="$i"/><xsl:with-param name="kind" select="'before-evenpage'"/></xsl:call-template>
		<xsl:call-template name="part-region"><xsl:with-param name="i" select="$i"/><xsl:with-param name="kind" select="'after-evenpage'"/></xsl:call-template>
		<xsl:call-template name="part-region"><xsl:with-param name="i" select="$i"/><xsl:with-param name="kind" select="'before-default'"/></xsl:call-template>
		<xsl:call-template name="part-region"><xsl:with-param name="i" select="$i"/><xsl:with-param name="kind" select="'after-default'"/></xsl:call-template>
		<xsl:call-template name="part-static-content">
			<xsl:with-param name="i" select="$i + 1"/>
			<xsl:with-param name="n" select="$n"/>
		</xsl:call-template>
	</xsl:if>
  </xsl:template>

  <xsl:template name="part-region">
	<xsl:param name="i"/>
	<xsl:param name="kind"/>
	<xsl:if test="java:org.docx4j.convert.out.fo.XsltFOFunctions.hasPartHeaderFooter($conversionContext, number($i), string($kind))">
		<xsl:variable name="partname"
			select="java:org.docx4j.convert.out.fo.XsltFOFunctions.inPartHeaderFooter($conversionContext, number($i), string($kind))" />
		<fo:static-content flow-name="{java:org.docx4j.convert.out.fo.XsltFOFunctions.partFlowName($conversionContext, number($i), string($kind))}">
			<xsl:apply-templates
				select="java:org.docx4j.convert.out.fo.XsltFOFunctions.getPartHeaderFooter($conversionContext, number($i), string($kind))" />
		</fo:static-content>
	</xsl:if>
  </xsl:template>

  <xsl:template match="w:sdt">
  	<xsl:choose>
  		<xsl:when test="starts-with(./w:sdtPr/w:tag/@w:val, 'XSLT_Part')">
  			<!-- a merged continuous section at which the page-sequence's vertical margins
  			     change (ConversionSectionWrapperFactory, CR-031): its content as it stands,
  			     marked for the page masters chosen by content -->
			<xsl:variable name="childResults">
	  			<xsl:apply-templates select="w:sdtContent/*"/>
			</xsl:variable>
		  	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.stampPart(
		  		$conversionContext, string(./w:sdtPr/w:tag/@w:val), $childResults)"/>
  		</xsl:when>
  		<xsl:when test="starts-with(./w:sdtPr/w:tag/@w:val, 'XSLT_Cols')">
  			<!-- a part of a merged page-sequence with fewer columns than the sequence
  			     (ConversionSectionWrapperFactory): a block spanning them all -->
			<xsl:variable name="childResults">
	  			<xsl:apply-templates select="w:sdtContent/*"/>
			</xsl:variable>
		  	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.spanAllBlock(
		  		string(./w:sdtPr/w:tag/@w:val), $childResults)"/>
  		</xsl:when>
  		<xsl:when test="starts-with(./w:sdtPr/w:tag/@w:val, 'XSLT_Ind')">
  			<!-- a part of a merged page-sequence with other page margins
  			     (ConversionSectionWrapperFactory): the difference is added to the
  			     indents of its paragraphs and tables -->
			<xsl:variable name="childResults">
	  			<xsl:apply-templates select="w:sdtContent/*"/>
			</xsl:variable>
		  	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.shiftIndents(
		  		string(./w:sdtPr/w:tag/@w:val), $childResults)"/>
  		</xsl:when>
  		<xsl:when test="contains(./w:sdtPr/w:tag/@w:val, 'XSLT_')">
  			<!-- An SDT we've inserted to handle adjacent borders/shading nodes -->
  			<xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.logWarn($conversionContext, 'XSLT_')" />

			<xsl:variable name="childResults">
	  			<xsl:apply-templates select="w:sdtContent/*"/>
			</xsl:variable>
		
		  	<xsl:choose>
  				<xsl:when test="./w:sdtContent/w:p[1]/w:pPr">
<!--  				
		  			<xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.logWarn($conversionContext, 'pPr case')" />
		  			<xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.logDebug($conversionContext, $childResults, 'pPr case')" />
  -->  				
					<xsl:variable name="pPrNode" select="./w:sdtContent/w:p[1]/w:pPr" />
				  	
					<xsl:variable name="pStyleVal" select="string( w:pPr/w:pStyle/@w:val )" />  	

			  		<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createBlockForSdt( 
	  					$conversionContext, $pPrNode, $pStyleVal, $childResults, string(./w:sdtPr/w:tag/@w:val))" />
  				
  				</xsl:when>
  				<xsl:when test="./w:sdtContent/w:sdt/w:sdtContent/w:p[1]/w:pPr">
  				
					<xsl:variable name="pPrNode" select="./w:sdtContent/w:sdt/w:sdtContent/w:p[1]/w:pPr" />
				  	
					<xsl:variable name="pStyleVal" select="string( w:pPr/w:pStyle/@w:val )" />  	

			  		<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createBlockForSdt( 
	  					$conversionContext, $pPrNode, $pStyleVal, $childResults, string(./w:sdtPr/w:tag/@w:val))" />
  				
  				</xsl:when>
  				<xsl:when test="./w:sdtPr/w:rPr">
  				
					<xsl:variable name="rPrNode" select="./w:sdtPr/w:rPr" />

			  		<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createInlineForSdt( 
	  					$conversionContext, $rPrNode, $childResults, string(./w:sdtPr/w:tag/@w:val))" />
  				
  				</xsl:when>  				
		  		<xsl:otherwise>
		  			<!-- Should not happen. -->
  					<xsl:apply-templates select="w:sdtContent/*"/>
  				</xsl:otherwise>  				  				
  			</xsl:choose>

  			<xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.logWarn($conversionContext, '.. XSLT_ done')" />

  		
  		</xsl:when>
  		<xsl:otherwise>
  			<xsl:apply-templates select="w:sdtContent/*"/>
  		</xsl:otherwise>
  	</xsl:choose>
  </xsl:template>


  
  <xsl:template match="w:lastRenderedPageBreak" />

  <!--  +++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->
  <!--  +++++++++++++++++++ image support +++++++++++++++++++++++ -->
  <!--  +++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->

  <xsl:template match="w:drawing">
	<xsl:apply-templates select="*"/>
  </xsl:template>

  <xsl:template match="wp:inline|wp:anchor">
  
  	<xsl:variable name="wpinline" select="."/>
  	
  	<xsl:choose>
  		<!--  sanity check -->
  		<xsl:when test="./a:graphic/a:graphicData/pic:pic">
  		
		   	<xsl:copy-of select="java:org.docx4j.model.images.WordXmlPictureE20.createXslFoImgE20( 
		   			$conversionContext,
		  			$wpinline)" />  		
  		</xsl:when>
  		<xsl:when test="./a:graphic/a:graphicData/wps:wsp/wps:txbx/w:txbxContent">
  			<!--  a DrawingML shape's text box; positioned by WordLayoutFixups as an
  			      anchored picture is (17.0.5) -->
			<xsl:variable name="childResults">
	  			<xsl:apply-templates select="./a:graphic/a:graphicData/wps:wsp/wps:txbx/w:txbxContent/*"/>
			</xsl:variable>
		   	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createShapeTextBox(
		   			$conversionContext, $wpinline, $childResults)" />
  		</xsl:when>
  		<xsl:when test="./a:graphic/a:graphicData/wpg:wgp or ./a:graphic/a:graphicData/wpc:wpc or ./a:graphic/a:graphicData/lc:lockedCanvas">
  			<!--  a DrawingML group or canvas: drawn as one, each of its shapes' text boxes converted in
  			      document order, a box each, for the container at its box (17.3.7, CR-080 phase 3); a locked
  			      canvas drawn as a group, its text and a SmartArt diagram in it drawn (CR-082 phase 6) -->
			<xsl:variable name="childResults">
				<xsl:for-each select="./a:graphic/a:graphicData//wps:wsp[wps:txbx/w:txbxContent][count(ancestor::w:txbxContent) = count(current()/ancestor::w:txbxContent)]">
					<box><xsl:apply-templates select="wps:txbx/w:txbxContent/*"/></box>
				</xsl:for-each>
			</xsl:variable>
		   	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createShapeGroup(
		   			$conversionContext, $wpinline, $childResults)" />
  		</xsl:when>
  		<xsl:when test="./a:graphic/a:graphicData/wps:wsp">
  			<!--  a DrawingML shape with no text box: drawn as a picture of its extent, placed and wrapped as a
  			      picture is (17.3.7, CR-080 phases 2 and 4) -->
		   	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createShapeDrawing(
		   			$conversionContext, $wpinline)" />
  		</xsl:when>
  		<xsl:when test="./a:graphic/a:graphicData/dgm:relIds">
  			<!--  a SmartArt diagram: its shapes drawn from its drawing cache as a picture of its extent, placed and
  			      wrapped as a picture is; one with no cache keeps its extent, empty (17.3.7, CR-082 phase 1) -->
		   	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createSmartArt(
		   			$conversionContext, $wpinline)" />
  		</xsl:when>
  		<xsl:when test="./a:graphic/a:graphicData[@uri='http://schemas.openxmlformats.org/drawingml/2006/chart' or @uri='http://schemas.microsoft.com/office/drawing/2014/chartex']">
  			<!--  a chart: its box, a space of the drawing's extent, holding the chart drawn
  			      where docx4j-chart-render draws it (17.3.3, CR-035, CR-037) -->
		   	<xsl:copy-of select="java:org.docx4j.model.chart.ChartBox.createXslFo(
		   			$conversionContext, $wpinline)" />
  		</xsl:when>
  		<xsl:otherwise>
  		
			<xsl:copy-of 
				select="java:org.docx4j.convert.out.common.XsltCommonFunctions.notImplemented($conversionContext,., ' without pic:pic ' )" />  	  		
  		</xsl:otherwise>  	
  	</xsl:choose>
  	
    
  </xsl:template>
  

<xsl:template match="w:pict">

	<xsl:choose>
		<xsl:when test="(./v:shape | ./v:rect | ./v:roundrect | ./v:oval | ./v:line | ./v:polyline | ./v:arc | ./v:curve)/v:imagedata[@r:id or @o:relid or @r:pict or @r:href or @src or @o:href]">

	  		<xsl:variable name="wpict" select="."/>

		  	<!--  an absolutely positioned VML picture is placed as Word places it,
		  	      instead of taking a line at the end of its paragraph (17.1.0) -->
		  	<!--  its frame drawn where its shape is stroked (17.3.7, CR-086 phase 3) -->
		  	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createVmlPicture(
		  	$conversionContext,
  			$wpict,
  			$wpict,
  			string((./v:shape | ./v:rect | ./v:roundrect | ./v:oval | ./v:line | ./v:polyline | ./v:arc | ./v:curve)[v:imagedata][1]/@style),
  			string((./v:shape | ./v:rect | ./v:roundrect | ./v:oval | ./v:line | ./v:polyline | ./v:arc | ./v:curve)[v:imagedata][1]/w10:wrap/@type))" />
		</xsl:when>
		<xsl:when test="./v:group">
			<!--  a VML group drawn as one, its WordArt and pictures over it, each of its text boxes' text converted in
			      document order, a box each, for the container at its shape's box (17.3.7, CR-086 phase 4; CR-083
			      phase 4 drew a group's WordArt alone) -->
			<xsl:variable name="childResults">
				<xsl:for-each select="./v:group//v:textbox[w:txbxContent][parent::*/parent::v:group][count(ancestor::v:group) - count(current()/ancestor::v:group) &lt;= 16][count(ancestor::w:txbxContent) = count(current()/ancestor::w:txbxContent)]">
					<box><xsl:apply-templates select="w:txbxContent/*"/></box>
				</xsl:for-each>
			</xsl:variable>
		  	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createVmlGroup(
		  	$conversionContext, ., $childResults)" />
		</xsl:when>
		<xsl:when test="./v:shape/v:textpath or //v:shapetype[concat('#', @id) = current()/v:shape/@type]/v:textpath">
			<!--  VML WordArt, drawn from its shapetype's path and formulas (17.3.7, CR-083 phase 4) -->
		  	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createVmlWordArt(
		  	$conversionContext, .)" />
		</xsl:when>
		<xsl:when test="(./v:shape | ./v:rect | ./v:roundrect | ./v:oval | ./v:line | ./v:polyline | ./v:arc | ./v:curve)/v:textbox">
			<!--  a text box (from 3.0.1): in any VML element, as the visitor takes it (17.3.7, CR-086 phase 3: a
			      v:roundrect's and a v:oval's were lost); its shape drawn under its text -->
			<xsl:variable name="childResults">
				<xsl:apply-templates  select="((./v:shape | ./v:rect | ./v:roundrect | ./v:oval | ./v:line | ./v:polyline | ./v:arc | ./v:curve)/v:textbox)[1]/w:txbxContent/*" />
			</xsl:variable>
	
			<xsl:variable name="currentNode" select="." />  			
	
			<!--  Create the XSL FO table in Java -->
		  	<xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.toNode(
		  		$conversionContext,$currentNode, $childResults)"/>	  		
			
		</xsl:when>
		<xsl:when test="(./v:shape | ./v:rect | ./v:roundrect | ./v:oval | ./v:line | ./v:polyline | ./v:arc | ./v:curve)[not(v:textbox) and not(v:imagedata[@r:id or @o:relid or @r:pict or @r:href or @src or @o:href])]">
			<!--  a VML shape drawn: a preset element or a v:shape, with no picture and no text box (17.3.7, CR-086 phase 2);
			      a horizontal rule (o:hr) too (phase 3) -->
		  	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createVmlShape(
		  	$conversionContext, .)" />
		</xsl:when>
		<xsl:otherwise>
			<xsl:comment>TODO: handle w:pict containing other than ./v:shape/v:imagedata</xsl:comment>
			<xsl:copy-of 
				select="java:org.docx4j.convert.out.common.XsltCommonFunctions.notImplemented($conversionContext,., ' without v:imagedata ' )" />  	  		
		</xsl:otherwise>
	</xsl:choose>

</xsl:template>


<!--  An embedded object (Equation Editor or MathType, an embedded workbook or
      Visio drawing, an OLE icon).  Word draws it as the preview picture its
      v:imagedata points at, so it takes exactly the w:pict path above - including
      the metafile renderer for the WMF/EMF an equation preview usually is, and
      the anchored placement of a position:absolute shape.  Until 17.1.0 neither
      FO exporter matched w:object at all, so the preview was simply lost (CR-011).
      Where there is no v:imagedata, nothing is emitted (as for w:pict).  -->
<xsl:template match="w:object">

	<xsl:choose>
		<xsl:when test="(./v:shape | ./v:rect | ./v:roundrect | ./v:oval | ./v:line | ./v:polyline | ./v:arc | ./v:curve)/v:imagedata[@r:id or @o:relid or @r:pict or @r:href or @src or @o:href]">

	  		<xsl:variable name="wobject" select="."/>

		  	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createVmlPicture(
		  	$conversionContext,
  			$wobject,
  			$wobject,
  			string((./v:shape | ./v:rect | ./v:roundrect | ./v:oval | ./v:line | ./v:polyline | ./v:arc | ./v:curve)[v:imagedata][1]/@style),
  			string((./v:shape | ./v:rect | ./v:roundrect | ./v:oval | ./v:line | ./v:polyline | ./v:arc | ./v:curve)[v:imagedata][1]/w10:wrap/@type))" />
		</xsl:when>
		<xsl:when test="./v:group">
			<!--  a VML group drawn as one, as in a w:pict (vs18-10), its WordArt and pictures over it, each of its text boxes' text converted in
			      document order, a box each, for the container at its shape's box (17.3.7, CR-086 phase 4; CR-083
			      phase 4 drew a group's WordArt alone) -->
			<xsl:variable name="childResults">
				<xsl:for-each select="./v:group//v:textbox[w:txbxContent][parent::*/parent::v:group][count(ancestor::v:group) - count(current()/ancestor::v:group) &lt;= 16][count(ancestor::w:txbxContent) = count(current()/ancestor::w:txbxContent)]">
					<box><xsl:apply-templates select="w:txbxContent/*"/></box>
				</xsl:for-each>
			</xsl:variable>
		  	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createVmlGroup(
		  	$conversionContext, ., $childResults)" />
		</xsl:when>
		<xsl:when test="(./v:shape | ./v:rect | ./v:roundrect | ./v:oval | ./v:line | ./v:polyline | ./v:arc | ./v:curve)[not(v:textbox) and not(v:imagedata[@r:id or @o:relid or @r:pict or @r:href or @src or @o:href])]">
			<!--  a VML shape drawn, as in a w:pict (17.3.7, CR-086 phase 2); a horizontal rule too (phase 3) -->
		  	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.createVmlShape(
		  	$conversionContext, .)" />
		</xsl:when>
		<xsl:otherwise>
			<xsl:comment>TODO: handle w:object containing other than ./v:shape/v:imagedata</xsl:comment>
		</xsl:otherwise>
	</xsl:choose>

</xsl:template>


  <!--  +++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->
  <!--  +++++++++++++++++++ table support +++++++++++++++++++++++ -->
  <!--  +++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->


<!-- 
                    <w:tbl>
                        <w:tblPr>
                            <w:tblStyle w:val="TableGrid"/>
                            <w:tblW w:type="auto" w:w="0"/>
                            <w:tblLook w:val="04A0"/>
                        </w:tblPr>
                        <w:tblGrid>
                            <w:gridCol w:w="3561"/>
                            <w:gridCol w:w="3561"/>
                            <w:gridCol w:w="3561"/>
                        </w:tblGrid>
                        <w:tr>
                            <w:tc>
                                <w:tcPr>

 -->
  <xsl:template match="w:tbl">

  	<xsl:call-template name="pretty-print-block"/>

		<xsl:variable name="childResults">
			<xsl:apply-templates /> <!--  select="*[not(name()='w:tblPr' or name()='w:tblGrid')]" /-->
		</xsl:variable>

		<xsl:variable name="currentNode" select="." />  			

		<!--  Create the XSL FO table in Java -->
	  	<xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.toNode($conversionContext,$currentNode, $childResults)"/>	  		
	  			  		
  </xsl:template>
  
<xsl:template match="w:tblPr|w:trPr"/>  
<xsl:template match="w:tblGrid"/>  
<xsl:template match="w:tr|w:tc">
	<xsl:copy>
		<!--xsl:apply-templates select="@*"/-->	
		<xsl:apply-templates/>
	</xsl:copy>
</xsl:template>  
<xsl:template match="w:tcPr"/>

  <!--  +++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->
  <!--  +++++++++++++++++++  other stuff  +++++++++++++++++++++++ -->
  <!--  +++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->

  
<xsl:template match="w:sectPr">
	<xsl:comment>sectPr ignored</xsl:comment>
</xsl:template>


	<xsl:template match="w:proofErr" />

	<xsl:template match="w:softHyphen">
		<xsl:text>&#xAD;</xsl:text>
	</xsl:template>

	<xsl:template match="w:noBreakHyphen">
		<!-- An ordinary hyphen, and nothing else.  There is no glyph for NON-BREAKING
		     HYPHEN &#x2011; in many fonts, and the zero-width no-break space &#xFEFF;
		     that used to follow the hyphen here (as suggested at
		     http://www.sagehill.net/docbookxsl/PrintCustomEx.html#Hyphenation) is worse
		     than nothing: FOP charges it the font's notdef advance on the glyph path
		     and paints no ink, opening a 0.8em hole after every non-breaking hyphen.
		     See FOExporterVisitorGenerator, which measured it.  -->
		<xsl:text>-</xsl:text>
	</xsl:template>

	<xsl:template match="w:br">
	
		<!--  Is there a w:br immediately before this one?
		
		      If this is the first child of this w:r, and the w:r is preceded by another w:r, look at its last child
		
			  If this is not the first child of this w:r, look at the preceding sibling
		 -->
		<xsl:variable name="predecessor"> 
			<xsl:choose>
				<xsl:when test="count(preceding-sibling::w:rPr)=1 and count(preceding-sibling::*)>1">
					<!--  take rPr into account -->
					<xsl:value-of select="local-name(preceding-sibling::*[1])"/>
				</xsl:when>
				<xsl:when test="count(preceding-sibling::w:rPr)=0 and count(preceding-sibling::*)>0">
					<xsl:value-of select="local-name(preceding-sibling::*[1])"/>
				</xsl:when>
				<xsl:when test="count(../preceding-sibling::*)>0">
					<xsl:value-of select="local-name(../preceding-sibling::*[1]/*[last()])"/>
				</xsl:when>
				<xsl:otherwise/>
			</xsl:choose>
		</xsl:variable>
		
<!-- 	<xsl:variable name="logging" 
			select="java:org.docx4j.convert.out.common.XsltCommonFunctions.logInfo($conversionContext, $predecessor)" />
			 -->			
		
		<!-- Word gives a break which opens a paragraph an empty line of its own, as it
		     does one which ends it (measured, CR-001 §4.3) -->
		<xsl:if test="not(@w:type='page') and not(@w:type='column')
				and count(preceding-sibling::*[self::w:t or self::w:tab or self::w:br or self::w:cr or self::w:drawing or self::w:pict or self::w:sym or self::w:footnoteReference or self::w:endnoteReference])=0
				and count(../preceding-sibling::*[self::w:r or self::w:hyperlink or self::w:fldSimple or self::w:sdt or self::w:smartTag or self::w:ins][.//w:t or .//w:tab or .//w:br or .//w:cr or .//w:drawing or .//w:pict or .//w:sym or .//w:footnoteReference or .//w:endnoteReference])=0
				and (count(following-sibling::*[self::w:t or self::w:tab or self::w:br or self::w:cr or self::w:drawing or self::w:pict or self::w:sym or self::w:footnoteReference or self::w:endnoteReference])&gt;0
				  or count(../following-sibling::*[self::w:r or self::w:hyperlink or self::w:fldSimple or self::w:sdt or self::w:smartTag or self::w:ins][.//w:t or .//w:tab or .//w:br or .//w:cr or .//w:drawing or .//w:pict or .//w:sym or .//w:footnoteReference or .//w:endnoteReference])&gt;0)">
			<xsl:variable name="leadBrP" select="ancestor::*[self::w:p][1]" />
			<xsl:variable name="leadBrPPrNode" select="$leadBrP/w:pPr" />
			<xsl:variable name="leadBrRPrNode" select="../w:rPr" />
			<xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.fontSelectorForGeneratedText(
				$conversionContext, $leadBrPPrNode, $leadBrRPrNode, '&#160;')" />
		</xsl:if>

		<xsl:choose>
			<xsl:when test="ancestor::w:footnote and not(@w:type='page') and not(@w:type='column')">
				<!-- in a footnote the block-in-inline idiom below is forbidden (XSL 1.1 6.6.7: an fo:inline
				     descending from fo:footnote may not have block-level children; FOP throws a
				     ValidationException and the whole export is lost, measured on a manual whose
				     footnote held two URLs on a w:br); U+2028 LINE SEPARATOR is an explicit break
				     for FOP's line breaker (CharUtilities.isExplicitBreak), no glyph drawn -->
				<xsl:text>&#x2028;</xsl:text>
			</xsl:when>
			<xsl:when test="$predecessor='br' and not(@w:type='page') and not(@w:type='column')">
				<!-- special case; see discussion in BrWriter -->
				<fo:block white-space-treatment="preserve" linefeed-treatment="preserve"><xsl:text> <!-- one carriage return -->				
</xsl:text></fo:block>
			</xsl:when>
			<xsl:otherwise>
				<!--  usual case -->
				<xsl:variable name="childResults">
					<xsl:apply-templates /> 
				</xsl:variable>
			
				<xsl:variable name="currentNode" select="." />  			
			
			     <xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.toNode($conversionContext,$currentNode, 
						$childResults)" />
			
			</xsl:otherwise>
		</xsl:choose>

		<!-- Word gives a break at the end of a paragraph an empty line of its own
		     (measured, CR-001 §6.10); a no-break space in the run's font makes one -->
		<xsl:if test="not(@w:type='page') and not(@w:type='column')
				and count(following-sibling::*[self::w:t or self::w:tab or self::w:br or self::w:cr or self::w:drawing or self::w:pict or self::w:sym or self::w:footnoteReference or self::w:endnoteReference])=0
				and count(../following-sibling::*[self::w:r or self::w:hyperlink or self::w:fldSimple or self::w:sdt or self::w:smartTag or self::w:ins][.//w:t or .//w:tab or .//w:br or .//w:cr or .//w:drawing or .//w:pict or .//w:sym or .//w:footnoteReference or .//w:endnoteReference])=0">
			<xsl:variable name="brP" select="ancestor::*[self::w:p][1]" />
			<xsl:variable name="brPPrNode" select="$brP/w:pPr" />
			<xsl:variable name="brRPrNode" select="../w:rPr" />
			<xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.fontSelectorForGeneratedText(
				$conversionContext, $brPPrNode, $brRPrNode, '&#160;')" />
		</xsl:if>
	  		  			
	</xsl:template>

<xsl:template match="w:cr">
	<!-- Word draws a w:cr as it does a w:br: one which opens or ends a paragraph has the empty line
	     a w:br has there (see the w:br template; measured on bench document 95e967cf7b, 17.3.9) -->
	<xsl:variable name="crBefore" select="count(preceding-sibling::*[self::w:t or self::w:tab or self::w:br or self::w:cr or self::w:drawing or self::w:pict or self::w:sym or self::w:footnoteReference or self::w:endnoteReference])
			+ count(../preceding-sibling::*[self::w:r or self::w:hyperlink or self::w:fldSimple or self::w:sdt or self::w:smartTag or self::w:ins][.//w:t or .//w:tab or .//w:br or .//w:cr or .//w:drawing or .//w:pict or .//w:sym or .//w:footnoteReference or .//w:endnoteReference])" />
	<xsl:variable name="crAfter" select="count(following-sibling::*[self::w:t or self::w:tab or self::w:br or self::w:cr or self::w:drawing or self::w:pict or self::w:sym or self::w:footnoteReference or self::w:endnoteReference])
			+ count(../following-sibling::*[self::w:r or self::w:hyperlink or self::w:fldSimple or self::w:sdt or self::w:smartTag or self::w:ins][.//w:t or .//w:tab or .//w:br or .//w:cr or .//w:drawing or .//w:pict or .//w:sym or .//w:footnoteReference or .//w:endnoteReference])" />
	<xsl:variable name="crPPrNode" select="ancestor::*[self::w:p][1]/w:pPr" />
	<xsl:variable name="crRPrNode" select="../w:rPr" />
	<xsl:if test="$crBefore=0">
		<xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.fontSelectorForGeneratedText(
			$conversionContext, $crPPrNode, $crRPrNode, '&#160;')" />
	</xsl:if>
	<xsl:choose>
		<xsl:when test="ancestor::w:footnote">
			<!-- as w:br above: no block inside a footnote's inline -->
			<xsl:text>&#x2028;</xsl:text>
		</xsl:when>
		<xsl:otherwise>
			<fo:block white-space-treatment="preserve"> </fo:block>
		</xsl:otherwise>
	</xsl:choose>
	<xsl:if test="$crAfter=0">
		<xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.fontSelectorForGeneratedText(
			$conversionContext, $crPPrNode, $crRPrNode, '&#160;')" />
	</xsl:if>
</xsl:template>

<!--  <w:sym w:font="Wingdings" w:char="F04A"/> -->
<xsl:template match="w:sym">

	<xsl:variable name="childResults">
		<xsl:apply-templates /> 
	</xsl:variable>

	<xsl:variable name="currentNode" select="." />  			

     <xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.toNode($conversionContext,$currentNode, 
			$childResults)" />
  		  			
</xsl:template>



  <xsl:template name="OutputTlcChar"> <!--  From MS stylesheet -->
    <xsl:param name="count" select="0"/>
    <xsl:param name="tlc" select="' '"/>
    <xsl:value-of select="$tlc"/>
    <xsl:if test="$count > 1">
      <xsl:call-template name="OutputTlcChar">
        <xsl:with-param name="count" select="$count - 1"/>
        <xsl:with-param name="tlc" select="$tlc"/>
      </xsl:call-template>
    </xsl:if>
  </xsl:template>

<!-- 

<w:p>
	<w:pPr><w:tabs><w:tab w:val="left" w:pos="4320"/></w:tabs></w:pPr>
	<w:r><w:t xml:space="preserve">Will tab.. </w:t></w:r>
	<w:r>
		<w:tab/>
		<w:t>3 inches</w:t>
	</w:r>
</w:p>

 -->
<xsl:template match="w:tab"> 

	<xsl:variable name="p" select="ancestor::*[self::w:p][1]" />

	<!--  The leader dots, and the spaces we use where there is no leader, are
	      characters we generate; there is no w:t to hang a font off, so unless we
	      set one, they'd be rendered/measured in the renderer's default font. -->
	<xsl:variable name="pPrNode" select="$p/w:pPr" />
	<xsl:variable name="rPrNode" select="../w:rPr" />

	<!-- With the Word layout managers on, a zero-length fo:leader the line manager
	     sizes from the tab stops on the paragraph's block; otherwise a fixed leader
	     for a tab that begins the paragraph, and three no-break spaces for any other
	     (see XsltFOFunctions.tabToFO). -->
	<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.tabToFO(
		$conversionContext, $pPrNode, $rPrNode,
		count(preceding-sibling::w:tab) + count(../preceding-sibling::w:r/w:tab) + count(../preceding-sibling::w:hyperlink//w:tab) + count(../preceding-sibling::w:fldSimple//w:tab),
		count(preceding-sibling::w:t) + count(../preceding-sibling::w:r/w:t) + count(../preceding-sibling::w:hyperlink//w:t) + count(../preceding-sibling::w:fldSimple//w:t),
		count(following-sibling::w:tab) + count(../following-sibling::w:r/w:tab) + count(../following-sibling::w:hyperlink//w:tab) + count(../following-sibling::w:fldSimple//w:tab))" />


</xsl:template>

<!-- 
      <w:ptab w:relativeTo="margin" w:alignment="right" w:leader="none"/>
    </w:r>
     -->
<xsl:template match="w:ptab[@w:alignment='right']">

	  <!-- With the Word layout managers on, a zero-length fo:leader the line manager
	       advances to the end of the line; otherwise a stretching leader
	       (see XsltFOFunctions.ptabToFO). -->
	  <xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.ptabToFO($conversionContext)" />

</xsl:template>

<!--
      <w:ptab w:relativeTo="margin" w:alignment="center" w:leader="none"/>
    </w:r>
     -->
<xsl:template match="w:ptab[@w:alignment='center']">

	  <!-- A centre tab stop at the middle of the line.  Until 17.2.0 this matched
	       nothing and a centre ptab produced no advance at all, so the field it should
	       have centred ran on from the one before it (CR-001 batch 43, M43). -->
	  <xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.ptabToFO(
	  	$conversionContext, 'ptab-center')" />

</xsl:template>


<xsl:template match="w:smartTag">
    <xsl:apply-templates />
</xsl:template>

<!-- 
  
		<w:hyperlink r:id="rId4" w:history="true">
			<w:r>
				<w:rPr>
				    <w:rStyle w:val="Hyperlink"/>
				</w:rPr>
				<w:t>hyperlink</w:t>
			</w:r>
		</w:hyperlink>
-->  
  <xsl:template match="w:hyperlink">
	<xsl:variable name="childResults">
		<xsl:apply-templates /> 
	</xsl:variable>

	<xsl:variable name="currentNode" select="." />  			

     <xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.toNode($conversionContext,$currentNode, 
			$childResults)" />
  </xsl:template>

<!-- <w:bookmarkStart w:id="0" w:name="mybm"/>  -->
<xsl:template match="w:bookmarkStart" >
	<xsl:variable name="childResults">
		<xsl:apply-templates /> 
	</xsl:variable>

	<xsl:variable name="currentNode" select="." />  			

     <xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.toNode($conversionContext,$currentNode, 
			$childResults)" />
</xsl:template>

<xsl:template match="w:bookmarkStart[@w:name='_GoBack']" />

<!-- A comment balloon's anchor (CR-100 phase 2b): an empty fo:wrapper where balloons are drawn, else nothing; the
     visitor writes the same (CommentMarkers).  Not among a table's rows, where FO takes no inline. -->
<xsl:template match="w:commentRangeStart|w:commentRangeEnd|w:commentReference">
	<xsl:if test="not(parent::w:tbl or parent::w:tr)">
		<xsl:variable name="markerId" select="java:org.docx4j.convert.out.fo.comments.CommentMarkers.markerId($conversionContext, .)" />
		<xsl:if test="string-length($markerId) &gt; 0">
			<fo:wrapper xmlns:docx4j="http://docx4j.org/fop/word-layout" id="{$markerId}" docx4j:anchor="true" />
		</xsl:if>
	</xsl:if>
</xsl:template>

<!-- A bookmark's end writes nothing, unless it is a tracked change's marker (an id from 0x40000000, CR-100 phase 7:
     RevisionsAsRuns), which is written as the comments' anchors are, for its change bar. -->
<xsl:template match="w:bookmarkEnd">
	<xsl:if test="number(@w:id) &gt;= 1073741824 and not(parent::w:tbl or parent::w:tr)">
		<xsl:variable name="markerId" select="java:org.docx4j.convert.out.fo.comments.CommentMarkers.markerId($conversionContext, .)" />
		<xsl:if test="string-length($markerId) &gt; 0">
			<fo:wrapper xmlns:docx4j="http://docx4j.org/fop/word-layout" id="{$markerId}" docx4j:anchor="true" />
		</xsl:if>
	</xsl:if>
</xsl:template>


  <!-- In a note's body, a reference to a note is written as nothing: no mark, no note, and no number used, as
       Word draws it (AbstractWmlConversionContext.isInNote).  So no note's body is converted inside another's. -->
  <xsl:template match="w:footnoteReference">
   <xsl:if test="not(java:org.docx4j.convert.out.common.XsltCommonFunctions.isInNote($conversionContext))">

	<xsl:variable name="fn"><xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.getNextFootnoteNumber($conversionContext)"/></xsl:variable>
	<xsl:variable name="id"><xsl:value-of select="string(@w:id)"/></xsl:variable>

	<!-- the number is generated, so it has no w:t to hang a font off; resolve it
	     from the run this reference belongs to -->
	<xsl:variable name="pPrNode" select="../../w:pPr" />
	<xsl:variable name="rPrNode" select="../w:rPr" />
	<xsl:variable name="fnStyled" select="java:org.docx4j.convert.out.common.XsltCommonFunctions.fontSelectorForGeneratedText(
			$conversionContext, $pPrNode, $rPrNode, string($fn))" />

	<!-- the number styled by the reference's run (Word's FootnoteReference style makes
	     it a superscript), and the note's paragraphs as the body, laid out as Word
	     does: no hanging indent, the number (w:footnoteRef) inline in the first paragraph.
	     The body inherits nothing of the paragraph the note is referenced from
	     (XsltFOFunctions.footnoteBody; CR-030 D10). -->
	<!-- the footnotes part current while the note is converted, its relationships its pictures' and links' (17.3.7) -->
	<xsl:variable name="noteContent">
	    <xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.enterFootnotesPart($conversionContext)"/>
	    <xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.enterNote($conversionContext)"/>
	    <xsl:apply-templates
				select="java:org.docx4j.convert.out.common.XsltCommonFunctions.getFootnote($conversionContext, $id)" />
	    <xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.exitNote($conversionContext)"/>
	    <xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.exitPart($conversionContext)"/>
	</xsl:variable>
	<fo:footnote>
	    <fo:inline><xsl:copy-of select="$fnStyled"/></fo:inline>
	    <xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.footnoteBody($noteContent)"/>
	  </fo:footnote>
   </xsl:if>
	    
  </xsl:template>
  
  <xsl:template match="w:footnote">
  	<xsl:apply-templates/>  
  </xsl:template>
  
  <!--  The number in the note itself, styled by its own run -->
  <xsl:template match="w:footnoteRef">
	<xsl:variable name="pPrNode" select="../../w:pPr" />
	<xsl:variable name="rPrNode" select="../w:rPr" />
	<xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.fontSelectorForGeneratedText(
			$conversionContext, $pPrNode, $rPrNode,
			string(java:org.docx4j.convert.out.common.XsltCommonFunctions.getCurrentFootnoteNumber($conversionContext)))" />
  </xsl:template>
  


  <xsl:template match="w:endnoteReference ">  
   <xsl:if test="not(java:org.docx4j.convert.out.common.XsltCommonFunctions.isInNote($conversionContext))">
    <xsl:variable name="fn"><xsl:value-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.getNextEndnoteNumber($conversionContext)"/></xsl:variable>
	<xsl:variable name="pPrNode" select="../../w:pPr" />
	<xsl:variable name="rPrNode" select="../w:rPr" />
    <!-- styled by the run alone: Word raises it only if the run (usually via the
         EndnoteReference style) is a superscript -->
    <xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.fontSelectorForGeneratedText(
			$conversionContext, $pPrNode, $rPrNode, string($fn))"/>
   </xsl:if>
  </xsl:template>

  <!--  The number in the note itself -->
  <xsl:template match="w:endnoteRef">
    <xsl:variable name="fn"><xsl:value-of select="count(../../../preceding-sibling::*)-1"/></xsl:variable>
	<xsl:variable name="pPrNode" select="../../w:pPr" />
	<xsl:variable name="rPrNode" select="../w:rPr" />
	<xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.fontSelectorForGeneratedText(
			$conversionContext, $pPrNode, $rPrNode, string($fn))"/>
  </xsl:template>  

  <xsl:template match="w:endnotes">
  		<xsl:apply-templates/>  
  </xsl:template>
  
  <xsl:template match="w:endnote[@w:id='0']"/>
  
  <xsl:template match="w:endnote[@w:id!='0']">
  	<xsl:apply-templates/>  
  </xsl:template>
    
  <xsl:template match="w:continuationSeparator" />

  <!--  Simple fields: several different types are supported, including PAGE, DATE, TIME, PRINTDATE, DOCPROPERTY -->
  <xsl:template match="w:fldSimple" >

		<xsl:variable name="childResults">
			<xsl:apply-templates/>
		</xsl:variable>

		<!-- the pPr of the containing w:p, so the writer can resolve the font -->
		<xsl:variable name="pPrNode" select="ancestor::w:p[1]/w:pPr" />

	  	<xsl:copy-of select="java:org.docx4j.convert.out.common.XsltCommonFunctions.toNode(
	  			$conversionContext,., $childResults, $pPrNode)"/>
  </xsl:template>

  <!--  Complex fields: update complex field definition level -->
  <xsl:template match="w:fldChar" >
		<xsl:copy-of 
			select="java:org.docx4j.convert.out.common.XsltCommonFunctions.updateComplexFieldDefinition($conversionContext, .)" />  	
  </xsl:template>
  
   <xsl:template match="w:customXml">
      <xsl:apply-templates />
   </xsl:template>

   <xsl:template match="w:customXmlPr" />  

  <!--  +++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->
  <!--  +++++++++++++++++++  alternate content     ++++++++++++++ -->
  <!--  +++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->

	<!-- Word draws the first mc:Choice whose @Requires names a namespace it understands,
	     and reaches the mc:Fallback only when it understands none of them; docx4j always
	     took the fallback.  See XSLTUtils.mcPreferredChoiceRequires (property
	     docx4j.jaxb.mc.preferChoice) for what we claim to understand and what it
	     measured.  The visitor pathway does the same in
	     AbstractVisitorExporterGenerator.walkJAXBElements.  @since 17.1.0 -->
	<xsl:template match="mc:AlternateContent" >
		<xsl:variable name="preferred"
			select="mc:Choice[java:org.docx4j.utils.XSLTUtils.mcPrefersChoice(string(@Requires))
			or java:org.docx4j.utils.XSLTUtils.mcSelectsChoice($conversionContext, .)][1]"/>
		<xsl:choose>
			<xsl:when test="$preferred">
				<xsl:variable name="info"
					select="concat('mc:AlternateContent selecting Choice Requires ',
							$preferred/@Requires,
							' containing ',
							local-name($preferred/*[1]))"/>
				<xsl:variable name="dummy"
					select="java:org.docx4j.convert.out.common.XsltCommonFunctions.logInfo($conversionContext,
					$info)" />
				<xsl:apply-templates select="$preferred/*" />
			</xsl:when>
			<xsl:otherwise>
				<xsl:variable name="info" 
					select="concat('mc:AlternateContent selecting Fallback ie ignoring mc:Choice Requires ', 
							mc:Choice/@Requires, 
							' containing ', 
							local-name(mc:Choice/*[1]))"/>
				<xsl:variable name="dummy"
					select="java:org.docx4j.convert.out.common.XsltCommonFunctions.logInfo($conversionContext, 
					$info)" />
				<xsl:apply-templates select="mc:Fallback/*" />
			</xsl:otherwise>
		</xsl:choose>
	</xsl:template>

  <!--  +++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->
  <!--  +++++++++++++++++++  no match     +++++++++++++++++++++++ -->
  <!--  +++++++++++++++++++++++++++++++++++++++++++++++++++++++++ -->

  <!-- Equations: MathML in fo:instream-foreign-object, rendered by jeuclid-fop
       (falls back to the equation's text if no MathML renderer is present).
       See CR-008-math-pdf-fo. -->
  <xsl:template match="m:oMathPara">
		<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.mathToFO($conversionContext, .)" />
  </xsl:template>
  <xsl:template match="m:oMath">
		<xsl:copy-of select="java:org.docx4j.convert.out.fo.XsltFOFunctions.mathToFO($conversionContext, .)" />
  </xsl:template>

  <xsl:template match="*">
		<xsl:copy-of
			select="java:org.docx4j.convert.out.common.XsltCommonFunctions.notImplemented($conversionContext,., '' )" />
  </xsl:template>

</xsl:stylesheet>
