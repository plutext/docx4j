
<xsl:stylesheet xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
    xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    xmlns:wne="http://schemas.microsoft.com/office/word/2006/wordml"
    xmlns:w14="http://schemas.microsoft.com/office/word/2010/wordml" 
    xmlns:w15="http://schemas.microsoft.com/office/word/2012/wordml" 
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
	xmlns:xalan="http://xml.apache.org/xalan"
	xmlns:mc="http://schemas.openxmlformats.org/markup-compatibility/2006"
    version="1.0"
        exclude-result-prefixes="java xalan w a o v WX aml w10 pkg wp pic mc">	
        

<xsl:output method="xml" encoding="utf-8" omit-xml-declaration="no" indent="yes" />

<xsl:param name="customXmlDataStorageParts"/> <!-- select="'passed in'"-->	
<xsl:param name="wmlPackage"/> <!-- select="'passed in'"-->	
<xsl:param name="sourcePart"/> <!-- select="'passed in'"-->	
<xsl:param name="xPathsMap"/> <!-- select="'passed in'"-->	
<xsl:param name="sequenceCounters"/>
<xsl:param name="bookmarkIdCounter"/>
<xsl:param name="bindingTraverserState"/>  <!--  TODO consolidate some/all above into $bindingTraverserState -->
<xsl:param name="repeatPositions"/> <!-- each repeat instance's position among those shown (CR-097) -->

  <xsl:template match="/ | @*|node()">
    <xsl:copy>
      <xsl:apply-templates select="@*|node()"/>
    </xsl:copy>
  </xsl:template>
  
 
<!-- docx4j 3.0.  If the w:sdtContent contains an existing w:drawing/wp:inline/a:graphic ..
     reuse it, so any formatting thus configured is used.
     We'll just replace the rId.. -->
  
  <xsl:template match=" @*|node()" mode="picture3">
	<xsl:param name="sdtPr" select="/.."/> 
    <xsl:copy>
      <xsl:apply-templates select="@*|node()"  mode="picture3">
	    	<xsl:with-param name="sdtPr" select="$sdtPr"/>
	    </xsl:apply-templates>
    </xsl:copy>
  </xsl:template>
  
  
  <xsl:template match="a:blip" mode="picture3" priority="1">
	<xsl:param name="sdtPr" select="/.."/> 
	<a:blip r:embed="{java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathInjectImageRelId(
								$wmlPackage,
								$sourcePart,
								$customXmlDataStorageParts,
								string($sdtPr/w:dataBinding/@w:storeItemID),
								string($sdtPr/w:dataBinding/@w:xpath),
								string($sdtPr/w:dataBinding/@w:prefixMappings) )}" />
<!--  if it was @r:link, it is now embedded -->
  </xsl:template>

<!-- docx4j 3.0.1.  Handle a rich text control which contains an image.
     Since this doesn't have a w:databinding, we can't just use mode="picture3"
     
     If the w:sdtContent contains an existing w:drawing/wp:inline/a:graphic ..
     reuse it, so any formatting thus configured is used.
     We'll just replace the rId.. -->
  <xsl:template match=" @*|node()" mode="picture3richtext">
	<xsl:param name="tag" select="/.."/> 
    <xsl:copy>
      <xsl:apply-templates select="@*|node()"  mode="picture3richtext">
			    	<xsl:with-param name="tag" select="$tag"/>
	    </xsl:apply-templates>
    </xsl:copy>
  </xsl:template>
  
  
  <xsl:template match="a:blip" mode="picture3richtext" priority="1">
	<xsl:param name="tag" select="/.."/> 
	<a:blip r:embed="{java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathInjectImageRelId(
								$wmlPackage,
								$sourcePart,
								$customXmlDataStorageParts,
								$xPathsMap,
								$tag )}" />
								
<!--  if it was @r:link, it is now embedded -->
  </xsl:template>
  
  
  <xsl:template match="w:sdt">  
  
  	<xsl:variable name="tag" select="string(w:sdtPr/w:tag/@w:val)"/>

	<xsl:variable name="parent" select="local-name(ancestor::*[self::w:body or self::w:hdr or self::w:ftr or self::w:p or self::w:r or self::w:tbl or self::w:tr or self::w:tc][1])" />
	<xsl:variable name="child"  select="local-name(descendant::*[self::w:p or self::w:r or self::w:t or self::w:tbl or self::w:tr or self::w:tc][1])" />
  	
	<!-- linked by its tag to XHTML or a Word document -->
	<xsl:variable name="rich" select="contains($tag, 'od:ContentType=application/xhtml+xml') or contains($tag, 'od:progid=Word.Document')" />

  	<xsl:choose>
  	
  		<xsl:when test="contains(string(w:sdtPr/w:tag/@w:val), 'w15:resultRepeatZero')">
			     <xsl:copy-of select="."/>  		
		</xsl:when>  

		<!-- CR-058 D4: a binding whose w:storeItemID names no part, and whose XPath fits no custom XML
		     part, is left as it is (Word shows its surface); one that fits a part is resolved to it by
		     StoreItemResolver in every lookup below, and its ID rewritten (the @w:storeItemID template). -->
  		<xsl:when test="w:sdtPr/w:dataBinding and not(java:org.docx4j.model.datastorage.StoreItemResolver.resolvable(
  						$customXmlDataStorageParts,
  						string(w:sdtPr/w:dataBinding/@w:storeItemID),
  						string(w:sdtPr/w:dataBinding/@w:xpath),
  						string(w:sdtPr/w:dataBinding/@w:prefixMappings)))">
			     <xsl:copy-of select="."/>
		</xsl:when>
  		<xsl:when test="w:sdtPr/w15:dataBinding and not(java:org.docx4j.model.datastorage.StoreItemResolver.resolvable(
  						$customXmlDataStorageParts,
  						string(w:sdtPr/w15:dataBinding/@w:storeItemID),
  						string(w:sdtPr/w15:dataBinding/@w:xpath),
  						string(w:sdtPr/w15:dataBinding/@w:prefixMappings)))">
			     <xsl:copy-of select="."/>
		</xsl:when>

		<!-- CR-106: a linked control round more than one value's place (a row, several cells, a table of more than one cell, a
		     table and a paragraph, a cell holding a table, or other controls; not looking inside a paragraph's text boxes) is left as it is, since Word can't read one without repairing it whatever is
		     written there; the controls inside it are bound. As LinkedPlace has it. $parent is the control's nearest block, so 'tbl'
		     is a control round rows. Not a repeating section, which wraps rows by design, nor an od:RptPosCon, whose w:dataBinding
		     is a condition on the item's position; a control whose tag only states OpenDoPE structure doesn't count as one inside.
		     A link only an od:xpath tag states counts too; XHTML or a Word document may take the place of anything but a row. -->
  		<xsl:when test="(w:sdtPr/w:dataBinding or w:sdtPr/w15:dataBinding
  								or (contains($tag, 'od:xpath') and not(contains($tag, 'od:Handler=picture') or contains($tag, 'od:condition') or contains($tag, 'od:repeat')
  									or contains($tag, 'od:rptd') or contains($tag, 'od:component') or contains($tag, 'od:resultConditionFalse') or contains($tag, 'od:resultRepeatZero'))))
  						and not(w:sdtPr/w15:repeatingSection or w:sdtPr/w15:repeatingSectionItem)
  						and not(contains($tag, 'od:RptPosCon'))
  						and ($parent='tbl'
  							or ((not($rich) or (w:sdtPr/w:dataBinding or w:sdtPr/w15:dataBinding) and not(w:sdtContent//w:tbl[count(ancestor::w:tc)=count(current()/ancestor::w:tc) and count(ancestor::w:p)=count(current()/ancestor::w:p)]))
  								and count(w:sdtContent//w:tc[count(ancestor::w:tc)=count(current()/ancestor::w:tc)
  									and count(ancestor::w:p)=count(current()/ancestor::w:p)
  									and count(ancestor::mc:Fallback)=count(current()/ancestor::mc:Fallback)]) &gt; 1)
  							or (not($rich) and (
  								w:sdtContent//w:sdt[not(w:sdtPr/w:tag[contains(@w:val, 'od:condition') or contains(@w:val, 'od:repeat')
  									or contains(@w:val, 'od:rptd') or contains(@w:val, 'od:RptPosCon') or contains(@w:val, 'od:component')
  									or contains(@w:val, 'od:resultConditionFalse') or contains(@w:val, 'od:resultRepeatZero')])]
  								or (not($parent='p' or $parent='r') and w:sdtContent/w:sdt and not(w:sdtContent/*[self::w:p or self::w:tbl or self::w:tr or self::w:tc or self::w:altChunk or self::mc:AlternateContent]))
  								or w:sdtContent//w:tc//w:tbl[count(ancestor::w:p)=count(current()/ancestor::w:p)]
  								or (w:sdtContent//w:tbl[count(ancestor::w:tc)=count(current()/ancestor::w:tc) and count(ancestor::w:p)=count(current()/ancestor::w:p)]
  									and (not(w:sdtContent//w:tc[count(ancestor::w:tc)=count(current()/ancestor::w:tc)])
  										or w:sdtContent//*[self::w:p or self::w:altChunk][count(ancestor::w:tc)=count(current()/ancestor::w:tc)])))))">
			<xsl:variable name="dummy" select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.leftAsItIs(
						string(w:sdtPr/w:alias/@w:val), $tag, string((w:sdtPr/w:dataBinding | w:sdtPr/w15:dataBinding)[1]/@w:xpath))" />
			<xsl:copy>
				<xsl:copy-of select="w:sdtPr"/>
				<xsl:value-of select="$dummy"/>
				<xsl:copy-of select="w:sdtEndPr"/>
				<w:sdtContent>
					<xsl:apply-templates select="w:sdtContent/node()"/>
				</w:sdtContent>
			</xsl:copy>
		</xsl:when>

		<!--  11.1.8 width=n|auto rich text cc containing w:drawing -->
		<!-- linked by w15:dataBinding to a whole document (Word 2013's rich-text mapping): left as it is (LinkedDocument) -->
  		<xsl:when test="w:sdtPr/w15:dataBinding and not($rich) and java:org.docx4j.model.datastorage.BindingTraverserXSLT.leavesLinkedDocument($wmlPackage, w:sdtPr)">
			<xsl:copy>
				<xsl:copy-of select="w:sdtPr"/>
				<xsl:copy-of select="w:sdtEndPr"/>
				<w:sdtContent>
					<xsl:apply-templates select="w:sdtContent/node()"/>
				</w:sdtContent>
			</xsl:copy>
  		</xsl:when>

  		<xsl:when test="contains(string(w:sdtPr/w:tag/@w:val), 'od:Handler=picture') and contains(string(w:sdtPr/w:tag/@w:val), 'width=')">
  		
			<xsl:copy>
			     <xsl:copy-of select="w:sdtPr"/>
			     
			     <xsl:if test="w:stdEndPr">
			     	<xsl:copy-of select="w:sdtEndPr"/>
		     	</xsl:if>
	
			     <w:sdtContent>
			     <!--  Let BPAI work out size -->
						<xsl:copy-of
						select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathInjectImage(
									$wmlPackage,
									$sourcePart,
									$customXmlDataStorageParts,
									$xPathsMap,
									$tag,
									$parent,
									$child)" /> 
			     </w:sdtContent>
			     
			</xsl:copy>
				
		</xsl:when>  		

		<!--  3.0.1 rich text cc containing w:drawing -->
  		<xsl:when test="contains(string(w:sdtPr/w:tag/@w:val), 'od:Handler=picture')">
  		
			<xsl:copy>
			     <xsl:copy-of select="w:sdtPr"/>
			     
			     <xsl:if test="w:stdEndPr">
			     	<xsl:copy-of select="w:sdtEndPr"/>
		     	</xsl:if>
	
			    <xsl:apply-templates select="w:sdtContent" mode="picture3richtext"> 
			    	<xsl:with-param name="tag" select="$tag"/>
			    </xsl:apply-templates>
			     
			</xsl:copy>
				
		</xsl:when>  		

  		<xsl:when test="w:sdtPr/w:dataBinding and w:sdtPr/w14:checkbox">
  			<!--  since 3.2.2, honour w:dataBinding -->
  			
			<xsl:copy>
				 <w:sdtPr>
				     <xsl:apply-templates select="w:sdtPr"/>
				 </w:sdtPr>
			     
			     <xsl:if test="w:stdEndPr">
			     	<xsl:copy-of select="w:sdtEndPr"/>
		     	</xsl:if>
			     
			     <w:sdtContent>
					<xsl:choose>
						<xsl:when test="w:sdtContent/w:tc">
							<w:tc>
								<xsl:if test="w:sdtContent/w:tc[1]/w:tcPr">
									<xsl:copy-of select="w:sdtContent/w:tc[1]/w:tcPr"/>
								</xsl:if>
								<!-- xsl:copy-of select="w:sdtContent/w:tc/w:p" /-->
								<xsl:copy-of
								select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.w14Checkbox(
												$wmlPackage,
												$sourcePart,
												$customXmlDataStorageParts,
												w:sdtPr,
												'tc',
												$child)" />
							</w:tc>
						</xsl:when>
						<xsl:otherwise>
								<xsl:copy-of
								select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.w14Checkbox(
												$wmlPackage,
												$sourcePart,
												$customXmlDataStorageParts,
												w:sdtPr,
												$parent,
												$child)" />
						</xsl:otherwise>
					</xsl:choose>			     
			     </w:sdtContent>
			</xsl:copy>    			
		</xsl:when>  		

  		<xsl:when test="w:sdtPr/w:dataBinding and w:sdtPr/w:picture">
  			<!--  honour w:dataBinding -->
  			
  			<xsl:choose>
  				<xsl:when test="java:org.docx4j.model.datastorage.BindingTraverserXSLT.pictureValueIsEmpty(
								$wmlPackage,
								$customXmlDataStorageParts,
								string(w:sdtPr/w:dataBinding/@w:storeItemID),
								string(w:sdtPr/w:dataBinding/@w:xpath),
								string(w:sdtPr/w:dataBinding/@w:prefixMappings))">
  					<!-- CR-063 D11 (check 71): an empty node shows docx4j's placeholder picture in Word's form:
  					     w:showingPlcHdr, and the placeholder drawing as the content. A control already showing a
  					     placeholder drawing (the flag on, a blip in the content) is copied as it is. -->
					<xsl:choose>
						<xsl:when test="w:sdtPr/w:showingPlcHdr[not(@w:val='0' or @w:val='false')] and w:sdtContent//a:blip">
							<xsl:copy-of select="."/>
						</xsl:when>
						<xsl:otherwise>
							<xsl:copy>
							     <w:sdtPr>
							     	<xsl:copy-of select="w:sdtPr/@*|w:sdtPr/node()[not(self::w:showingPlcHdr)]"/>
							     	<w:showingPlcHdr/>
							     </w:sdtPr>
							     <xsl:if test="w:stdEndPr">
							     	<xsl:copy-of select="w:sdtEndPr"/>
						     	</xsl:if>
							     <w:sdtContent>
										<xsl:copy-of
										select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.picturePlaceholder(
													$wmlPackage,
													$sourcePart,
													$parent,
													$child)" />
							     </w:sdtContent>
							</xsl:copy>
						</xsl:otherwise>
					</xsl:choose>
  				</xsl:when>
  				<xsl:when test="w:sdtContent//a:blip"><!-- docx4j 3.0 -->
  					
					<xsl:copy>
					     <!-- a value: the flag, if the template had it, goes (CR-063 D11) -->
					     <w:sdtPr>
					     	<xsl:copy-of select="w:sdtPr/@*|w:sdtPr/node()[not(self::w:showingPlcHdr)]"/>
					     </w:sdtPr>
					     
					     <xsl:if test="w:stdEndPr">
					     	<xsl:copy-of select="w:sdtEndPr"/>
				     	</xsl:if>
		
					    <xsl:apply-templates select="w:sdtContent" mode="picture3"> 
					    	<xsl:with-param name="sdtPr" select="w:sdtPr"/>
					    </xsl:apply-templates>
					     
					</xsl:copy>
  				
  				</xsl:when>
  				<xsl:otherwise>
  					<!--  fallback to pre v3 approach -->
					<xsl:copy>
					     <w:sdtPr>
					     	<xsl:copy-of select="w:sdtPr/@*|w:sdtPr/node()[not(self::w:showingPlcHdr)]"/>
					     </w:sdtPr>
					     
					     <xsl:if test="w:stdEndPr">
					     	<xsl:copy-of select="w:sdtEndPr"/>
				     	</xsl:if>
		
					     
					     <w:sdtContent>
									<xsl:copy-of
									select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathInjectImage(
												$wmlPackage,
												$sourcePart,
												$customXmlDataStorageParts,
												string(w:sdtPr/w:dataBinding/@w:storeItemID),
												string(w:sdtPr/w:dataBinding/@w:xpath),
												string(w:sdtPr/w:dataBinding/@w:prefixMappings),
												$parent,
												$child,
												string(w:sdtContent//wp:extent[1]/@cx), 
												string(w:sdtContent//wp:extent[1]/@cy))" />
					     </w:sdtContent>
					</xsl:copy>
  				
  				</xsl:otherwise>
  			</xsl:choose>
		</xsl:when>

		<xsl:when test="w:sdtPr/w:dataBinding and w:sdtPr/w:date">
		<!--  honour w:dataBinding. The content is generated first, so the w:sdtPr template can add
		      w:showingPlcHdr where an empty value gave the placeholder (CR-058 D3, as Word 365 shows it). -->
			<xsl:variable name="dateContent"
				select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathDate(
							$wmlPackage,
							$sourcePart,
							$customXmlDataStorageParts,
							w:sdtPr,
							$parent,
							$child,
							w:sdtPr/w:date)" />
			<xsl:variable name="shownDateContent"
				select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.placeholderContent(
							$wmlPackage, w:sdtPr, xalan:nodeset($dateContent))" />
			<xsl:copy>
				<w:sdtPr>
					<xsl:apply-templates select="w:sdtPr">
						<xsl:with-param name="content" select="xalan:nodeset($dateContent)"/>
						<xsl:with-param name="ownContent" select="true()"/>
					</xsl:apply-templates>
				</w:sdtPr>

				<xsl:if test="w:stdEndPr">
					<xsl:copy-of select="w:sdtEndPr"/>
				</xsl:if>

				<w:sdtContent>
					<xsl:choose>
						<xsl:when test="w:sdtContent/w:tc">
							<w:tc>
								<xsl:if test="w:sdtContent/w:tc[1]/w:tcPr">
									<xsl:copy-of select="w:sdtContent/w:tc[1]/w:tcPr"/>
								</xsl:if>
								<xsl:copy-of select="$shownDateContent" />
							</w:tc>
						</xsl:when>
						<xsl:otherwise>
							<xsl:copy-of select="$shownDateContent" />
						</xsl:otherwise>
					</xsl:choose>
				</w:sdtContent>
			</xsl:copy>
		</xsl:when>
  	
		<!-- XHTML round a cell: what is converted goes inside the cell there is, which keeps its w:tcPr and, as Word
		     requires, ends with a paragraph (since 17.3.10; it took the cell's place, so binding failed). -->
  		<xsl:when test="contains($tag, 'od:ContentType=application/xhtml+xml') and w:sdtContent/w:tc">
			<xsl:variable name="converted">
				<xsl:choose>
					<xsl:when test="java:org.docx4j.model.datastorage.BindingTraverserXSLT.importXHTMLMissing()">
						<xsl:copy-of select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.convertXHTMLtoAltChunk(
										$bindingTraverserState,
										$wmlPackage,
										$sourcePart,
										$customXmlDataStorageParts,
										$xPathsMap,
										w:sdtPr,
										'tc',
										'p',
										$sequenceCounters,
										$bookmarkIdCounter )"/>
					</xsl:when>
					<xsl:otherwise>
						<xsl:copy-of select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.convertXHTML(
										$bindingTraverserState,
										$wmlPackage,
										$sourcePart,
										$customXmlDataStorageParts,
										$xPathsMap,
										w:sdtPr,
										'tc',
										'p',
										$sequenceCounters,
										$bookmarkIdCounter )"/>
					</xsl:otherwise>
				</xsl:choose>
			</xsl:variable>
			<xsl:copy>
				<xsl:copy-of select="w:sdtPr"/>
				<xsl:copy-of select="w:sdtEndPr"/>
				<w:sdtContent>
					<xsl:choose>
						<xsl:when test="xalan:nodeset($converted)/*">
							<w:tc>
								<xsl:copy-of select="w:sdtContent/w:tc[1]/w:tcPr"/>
								<xsl:copy-of select="$converted"/>
								<xsl:if test="xalan:nodeset($converted)/*[last()][self::w:tbl]"><w:p/></xsl:if>
							</w:tc>
							<xsl:apply-templates select="w:sdtContent/w:tc[position() &gt; 1]"/>
						</xsl:when>
						<!-- nothing to put there (its XPath isn't known, say): as it was -->
						<xsl:otherwise><xsl:copy-of select="w:sdtContent/node()"/></xsl:otherwise>
					</xsl:choose>
				</w:sdtContent>
			</xsl:copy>
  		</xsl:when>

  		<xsl:when test="contains( string(w:sdtPr/w:tag/@w:val), 'od:ContentType=application/xhtml+xml' )">
  			<!--  Convert XHTML.
  			
  				  For all except the run-level case, we need to be able to have block level content.
  				  Which means we need to be inserting into a rich text control,
  				  which in turn means there can't be a w:sdtPr/w:dataBinding.  
  				  
  				  So the convertXHTML extension
  				  function must read xpath from the w:tag, which in turn means the Word Add-In 
  				  editor must write that.
  				    			
  			 -->
  			 
  			 <xsl:choose>

				<xsl:when
					test="java:org.docx4j.model.datastorage.BindingTraverserXSLT.importXHTMLMissing()"> 
					
					<!-- add an altChunk -->
			
					<xsl:copy>
						<xsl:copy-of select="w:sdtPr" />
						<w:sdtContent>
						
							<xsl:copy-of
							select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.convertXHTMLtoAltChunk(
										$bindingTraverserState,
										$wmlPackage,
										$sourcePart,
										$customXmlDataStorageParts,
										$xPathsMap,
										w:sdtPr,
										$parent,
										$child,
										$sequenceCounters,
										$bookmarkIdCounter )" />
							
						</w:sdtContent>
					</xsl:copy>
				</xsl:when>
				
	  			 <xsl:otherwise> <!--  rely on -ImportXTML -->
					<xsl:copy>
					     <xsl:copy-of select="w:sdtPr"/>
					     
					     <xsl:if test="w:stdEndPr">
					     	<xsl:copy-of select="w:sdtEndPr"/>
				     	</xsl:if>
					     
					     <w:sdtContent>
					     	
						  	<xsl:choose>
						  		<!--  Note that all branches of this choose currently do the same 
						  			  thing, so all it does is provide documentation for the various cases.
						  			    -->
						  		<xsl:when test="w:sdtContent/w:tbl">
						  		<!--  When the sdt contains a table, assume block level content is to replace it
						  		      (most likely, an XHTML table?).
						  		      
						  		      Tested/works for 2.8.0
						  		      
						  		      A future version could possibly read/re-use w:sdtContent/w:tbl/w:tblPr
						  		      if there were the same number of columns?
						  		       -->
									<xsl:copy-of
									select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.convertXHTML(
												$bindingTraverserState,
												$wmlPackage,
												$sourcePart,
												$customXmlDataStorageParts,
												$xPathsMap,
												w:sdtPr,
												$parent,
												$child,
												$sequenceCounters,
												$bookmarkIdCounter )" />
						  		</xsl:when>				  		
						  		<xsl:when test="w:sdtContent/w:tr">
						  			<!--  no reason in principle why we couldn't convert
						  			      an XHTML tr to w:tr.
						  			      
						  			      TODO currently xhtmlrenderer NPEs
						  			        
						  		      	  A future version could possibly read/re-use w:sdtContent/w:tr/w:trPr
						  			       -->
									<xsl:copy-of
									select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.convertXHTML(
												$bindingTraverserState,
												$wmlPackage,
												$sourcePart,
												$customXmlDataStorageParts,
												$xPathsMap,
												w:sdtPr,
												$parent,
												$child,
												$sequenceCounters,
												$bookmarkIdCounter )" />
						  		</xsl:when>				  		
						  		<xsl:when test="w:sdtContent/w:tc">
						  			<!--  no reason in principle why we couldn't convert
						  			      an XHTML table cell to w:tc.
						  			      
						  			      TODO currently xhtmlrenderer NPEs
						  			        
						  			       -->
									<xsl:copy-of
									select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.convertXHTML(
												$bindingTraverserState,
												$wmlPackage,
												$sourcePart,
												$customXmlDataStorageParts,
												$xPathsMap,
												w:sdtPr,
												$parent,
												$child,
												$sequenceCounters,
												$bookmarkIdCounter )" />
						  		</xsl:when>				  		
						  		<xsl:when test="w:sdtContent/w:p">
						  		
					  				<!--  
					  				
					  				preserve existing w:pPr mode? 
					  					<xsl:copy-of select="w:sdtContent/w:p/w:pPr"/>
					  				-->
					  				
					  				<!--  create runs -->
									<xsl:copy-of
									select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.convertXHTML(
												$bindingTraverserState,
												$wmlPackage,
												$sourcePart,
												$customXmlDataStorageParts,
												$xPathsMap,
												w:sdtPr,
												$parent,
												$child,
												$sequenceCounters,
												$bookmarkIdCounter )" />
						  		</xsl:when>
						  		<xsl:otherwise>  <!--  run level 
						  		
								       <w:sdtContent>
								          <w:r>
								            <w:rPr>				  			 
						  		
						  		--> 
						  			<!--  can we insert a fragment ie multiple runs? --> 		
									<xsl:copy-of
									select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.convertXHTML(
												$bindingTraverserState,
												$wmlPackage,
												$sourcePart,
												$customXmlDataStorageParts,
												$xPathsMap,
												w:sdtPr,
												$parent,
												$child,
												$sequenceCounters,
												$bookmarkIdCounter )" />
						  		</xsl:otherwise>  		
						  	</xsl:choose>    
					     </w:sdtContent>
					     
					</xsl:copy>  		  			
	  			 </xsl:otherwise>
  			 
  			 </xsl:choose>
  			 
  		</xsl:when>
  		
  		<xsl:when test="contains( string(w:sdtPr/w:tag/@w:val), 'od:progid=Word.Document' )">
  			<!--  Convert escaped Flat OPC XML.
  			
  				  We're inserting into a rich text control,
  				  which in turn means there can't be a w:sdtPr/w:dataBinding
  				  (though there could be a w15:dataBinding)  
  				  
  				  So (prior to w15:dataBinding) the extension function must read xpath from the w:tag, which in turn means the Word Add-In 
  				  editor must write that.
  				  
  				  201807: the NoXML/FabDocx AddIn writes the w15:dataBinding element. 

				  	TODO: handle the case where there is no OpenDoPE tag.  				    			
  			 -->
			<xsl:copy>
			     <xsl:copy-of select="w:sdtPr"/>
			     
			     <xsl:if test="w:stdEndPr">
			     	<xsl:copy-of select="w:sdtEndPr"/>
		     	</xsl:if>
			     
			     <w:sdtContent>

					<xsl:choose>
				  		<xsl:when test="w:sdtContent/w:tc">
							<w:tc>
								<xsl:copy-of select="w:sdtContent/w:tc[1]/w:tcPr"/>
								<xsl:copy-of
								select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.convertFlatOPC(
											$wmlPackage,
											$sourcePart,
											$customXmlDataStorageParts,
											$xPathsMap,
											$parent,
											$child,
											w:sdtPr/w:rPr,
											$tag )" />
							</w:tc>			     											
						</xsl:when>
						<xsl:otherwise>
							<xsl:copy-of
							select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.convertFlatOPC(
										$wmlPackage,
										$sourcePart,
										$customXmlDataStorageParts,
										$xPathsMap,
										$parent,
										$child,
										w:sdtPr/w:rPr,
										$tag )" />
						
						</xsl:otherwise>
					</xsl:choose>
										
			     </w:sdtContent>
			     
			</xsl:copy>  		  			
  		</xsl:when>
				  		
				  		  		
  		
  		<xsl:when test="contains(string(w:sdtPr/w:tag/@w:val), 'od:RptPosCon')">
  		
  		<!-- conditions are already evaluated, except those which are position dependent 
  		
  			 the position relates to the first ancestor repeat.
  			 
  			 See generally, http://stackoverflow.com/a/11464354/1031689
  		-->
  		
  		<!--  We need to calculate our position. See http://stackoverflow.com/questions/2606186/find-position-of-a-node-within-a-nodeset-using-xpath?rq=1
  		 -->
			<!--  [1] on the reverse axis selects the nearest such ancestor
				  (relevant where repeats are nested) -->
			<xsl:variable name="vNode" select="ancestor::w:sdt[contains(string(w:sdtPr/w:tag/@w:val), 'od:rptd')][1]" />

			<!--  The position is the instance's rank among the instances of its repeat which are shown, and
				  last() is the number of those (CR-097): an instance in which nothing is left to show, its
				  conditions false, isn't counted.  They are worked out in Java, once for the part, and looked
				  up here by the instance's w:id (RepeatInstancePositions), where the expression is evaluated
				  too.  Until 17.3.8 every identically tagged sibling was counted, here, and the expression
				  evaluated against that node set by dyn:evaluate. -->
			<xsl:variable name="result"
				select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.repeatPositionConditionHolds(
										$repeatPositions,
										$xPathsMap,
										boolean($vNode),
										string($vNode/w:sdtPr/w:id/@w:val),
										string(w:sdtPr/w:tag/@w:val))" />

            <xsl:choose>
                <xsl:when test="contains($result, 'true')">
        
                    <xsl:variable name="content">
                        <w:sdtContent>
                            <xsl:apply-templates select="w:sdtContent/*"/>
                        </w:sdtContent>
                    </xsl:variable>
        
                    <xsl:copy>
                    
                        <!--  if fragment contains w:hyperlink, then remove stuff from sdtPr -->
                        <w:sdtPr>
	                        <xsl:apply-templates select="w:sdtPr">
	                            <xsl:with-param
	                                name="content"
	                                select="xalan:nodeset($content)"/>
	                        </xsl:apply-templates>
                        </w:sdtPr>
        
                        <xsl:if test="w:stdEndPr">
                            <xsl:copy-of select="w:sdtEndPr"/>
                        </xsl:if>
        
                        <xsl:copy-of select="$content"/>
                    </xsl:copy>
        
                </xsl:when>
                <xsl:otherwise>
        					<!--  omit -->
                </xsl:otherwise>
            </xsl:choose>				
          		
          		</xsl:when>
  		
  		<xsl:when test="contains(string(w:sdtPr/w:tag/@w:val), 'od:xpath')">
  			<!--  honour extended bind (Word databinding only works when a element is returned);
  				  (this used to be in OpenDoPEHandler, but moved 13 Sept 2011 for docx4j 2.7.1.
  			      here we support boolean, integer. What to do with node-set?? -->

  			<xsl:variable name="content">
			     <w:sdtContent>
			     	<xsl:variable name="multiLine" select="w:sdtPr/w:text/@w:multiLine='1' or w:sdtPr/w:text/@w:multiLine='true' or w:sdtPr/w:text/@w:multiLine='yes'" /> 
			     	
				  	<xsl:choose>
				  		<xsl:when test="w:sdtContent/w:tbl">
				  			<w:tbl>
				  				<xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tblPr"/>
				  				<xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tblGrid"/>
					  			<w:tr>
					  				<xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tr[1]/w:trPr"/>
						  			<w:tc>
						  				<xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tr[1]/w:tc[1]/w:tcPr"/>
							  			<w:p>
							  				<xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tr[1]/w:tc[1]/w:p[1]/w:pPr"/>
							  				
											<xsl:copy-of
											select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
														$bindingTraverserState,
														$wmlPackage,
														$sourcePart,
														$customXmlDataStorageParts,
														$xPathsMap,
														w:sdtPr,
														$parent,
														$child,
														$multiLine, $bookmarkIdCounter)" />
										</w:p>
									</w:tc>
								</w:tr>
							</w:tbl>
				  		</xsl:when>				  		
				  		<xsl:when test="w:sdtContent/w:tr">
				  			<w:tr>
				  				<xsl:copy-of select="w:sdtContent/w:tr[1]/w:trPr"/>
					  			<w:tc>
					  				<xsl:copy-of select="w:sdtContent/w:tr[1]/w:tc[1]/w:tcPr"/>
						  			<w:p>
						  				<xsl:copy-of select="w:sdtContent/w:tr[1]/w:tc[1]/w:p[1]/w:pPr"/>
						  				
										<xsl:copy-of
										select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
													$bindingTraverserState,										
													$wmlPackage,
													$sourcePart,
													$customXmlDataStorageParts,
													$xPathsMap,
													w:sdtPr,
													$parent,
													$child,
													$multiLine, $bookmarkIdCounter)" />
									</w:p>
								</w:tc>
							</w:tr>
				  		</xsl:when>				  		
				  		<xsl:when test="w:sdtContent/w:tc">
				  			<w:tc>
				  				<!--  preserve existing w:tcPr -->
				  				<xsl:copy-of select="w:sdtContent/w:tc[1]/w:tcPr"/>
					  			<w:p>
					  				<!--  preserve existing w:pPr -->
					  				<xsl:copy-of select="w:sdtContent/w:tc[1]/w:p[1]/w:pPr"/>
					  				
					  				<!--  create runs -->
									<xsl:copy-of
									select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
												$bindingTraverserState,										
												$wmlPackage,
												$sourcePart,
												$customXmlDataStorageParts,
												$xPathsMap,
												w:sdtPr,
												$parent,
												$child,
												$multiLine, $bookmarkIdCounter)" />
								</w:p>
							</w:tc>
				  		</xsl:when>				  		
				  		<xsl:when test="w:sdtContent/w:p">
				  			<w:p>
				  				<!--  preserve existing w:pPr -->
				  				<xsl:copy-of select="w:sdtContent/w:p[1]/w:pPr"/>
				  				
				  				<!--  create runs -->
								<xsl:copy-of
								select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
											$bindingTraverserState,										
											$wmlPackage,
											$sourcePart,
											$customXmlDataStorageParts,
											$xPathsMap,
											w:sdtPr,
											$parent,
											$child,
											$multiLine, $bookmarkIdCounter)" />
							</w:p>
				  		</xsl:when>
				  		<xsl:otherwise>  <!--  run level --> 
				  			<!--  can we insert a fragment ie multiple runs? --> 		
							<xsl:copy-of
							select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
										$bindingTraverserState,										
										$wmlPackage,
										$sourcePart,
										$customXmlDataStorageParts,
										$xPathsMap,
										w:sdtPr,
										$parent,
										$child,
										$multiLine, $bookmarkIdCounter)" />
				  		</xsl:otherwise>  		
				  	</xsl:choose>    
			     </w:sdtContent>
			</xsl:variable>
			
			<xsl:copy>
	  				
				<!--  if fragment contains w:hyperlink, then remove stuff from sdtPr -->
				<w:sdtPr>
				     <xsl:apply-templates select="w:sdtPr">
						<xsl:with-param name="content" select="xalan:nodeset($content)"/>
						<xsl:with-param name="ownContent" select="true()"/>
					</xsl:apply-templates>
				</w:sdtPr>
			     
			     <xsl:if test="w:stdEndPr">
			     	<xsl:copy-of select="w:sdtEndPr"/>
		     	</xsl:if>
			
				<xsl:copy-of select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.placeholderContent(
								$wmlPackage, w:sdtPr, xalan:nodeset($content))"/>			     
			</xsl:copy>  		  	
					  			
  		</xsl:when>
  		
  		<xsl:when test="w:sdtPr/w15:dataBinding and not(w:sdtPr/w:richText) and not(w:sdtPr/w:docPartGallery)">
  			<!--  honour w15:dataBinding, from docx4j 3.3.7 
  			
  					(Flat OPC richText is handled earlier, provided it also has an OpenDoPE tag)
  			-->
  			
  			<xsl:variable name="content">
			     <w:sdtContent>
			     	<xsl:variable name="multiLine" select="w:sdtPr/w:text/@w:multiLine='1' or w:sdtPr/w:text/@w:multiLine='true' or w:sdtPr/w:text/@w:multiLine='yes'" /> 
			     	
				  	<xsl:choose>
				  		<xsl:when test="w:sdtContent/w:tbl">
				  			<w:tbl>
				  				<xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tblPr"/>
				  				<xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tblGrid"/>
					  			<w:tr>
					  				<xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tr[1]/w:trPr"/>
						  			<w:tc>
						  				<xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tr[1]/w:tc[1]/w:tcPr"/>
							  			<w:p>
							  				<xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tr[1]/w:tc[1]/w:p[1]/w:pPr"/>
							  				
											<xsl:copy-of
											select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
														$bindingTraverserState,										
														$wmlPackage,
														$sourcePart,
														$customXmlDataStorageParts,
														string(w:sdtPr/w15:dataBinding/@w:storeItemID),
														string(w:sdtPr/w15:dataBinding/@w:xpath),
														string(w:sdtPr/w15:dataBinding/@w:prefixMappings),
														w:sdtPr,
														$parent,
														$child,
														$multiLine, $bookmarkIdCounter)" />
										</w:p>
									</w:tc>
								</w:tr>
							</w:tbl>
				  		</xsl:when>				  		
				  		<xsl:when test="w:sdtContent/w:tr">
				  			<w:tr>
				  				<xsl:copy-of select="w:sdtContent/w:tr[1]/w:trPr"/>
					  			<w:tc>
					  				<xsl:copy-of select="w:sdtContent/w:tr[1]/w:tc[1]/w:tcPr"/>
						  			<w:p>
						  				<xsl:copy-of select="w:sdtContent/w:tr[1]/w:tc[1]/w:p[1]/w:pPr"/>
						  				
										<xsl:copy-of
										select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
													$bindingTraverserState,										
													$wmlPackage,
													$sourcePart,
													$customXmlDataStorageParts,
													string(w:sdtPr/w15:dataBinding/@w:storeItemID),
													string(w:sdtPr/w15:dataBinding/@w:xpath),
													string(w:sdtPr/w15:dataBinding/@w:prefixMappings),
													w:sdtPr,
													$parent,
													$child,
													$multiLine, $bookmarkIdCounter)" />
									</w:p>
								</w:tc>
							</w:tr>
				  		</xsl:when>				  		
				  		<xsl:when test="w:sdtContent/w:tc">
				  			<w:tc>
				  				<!--  preserve existing w:tcPr -->
				  				<xsl:copy-of select="w:sdtContent/w:tc[1]/w:tcPr"/>
					  			<w:p>
					  				<!--  preserve existing w:pPr -->
					  				<xsl:copy-of select="w:sdtContent/w:tc[1]/w:p[1]/w:pPr"/>
					  				
					  				<!--  create runs -->
									<xsl:copy-of
									select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
												$bindingTraverserState,										
												$wmlPackage,
												$sourcePart,
												$customXmlDataStorageParts,
												string(w:sdtPr/w15:dataBinding/@w:storeItemID),
												string(w:sdtPr/w15:dataBinding/@w:xpath),
												string(w:sdtPr/w15:dataBinding/@w:prefixMappings),
												w:sdtPr,
												$parent,
												$child,
												$multiLine, $bookmarkIdCounter)" />
								</w:p>
							</w:tc>
				  		</xsl:when>				  		
				  		<xsl:when test="w:sdtContent/w:p">
				  			<w:p>
				  				<!--  preserve existing w:pPr -->
				  				<xsl:copy-of select="w:sdtContent/w:p[1]/w:pPr"/>
				  				
				  				<!--  create runs -->
								<xsl:copy-of
								select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
											$bindingTraverserState,										
											$wmlPackage,
											$sourcePart,
											$customXmlDataStorageParts,
											string(w:sdtPr/w15:dataBinding/@w:storeItemID),
											string(w:sdtPr/w15:dataBinding/@w:xpath),
											string(w:sdtPr/w15:dataBinding/@w:prefixMappings),
											w:sdtPr,
											$parent,
											$child,
											$multiLine, $bookmarkIdCounter)" />
							</w:p>
				  		</xsl:when>
				  		<xsl:otherwise>  <!--  run level --> 
				  			<!--  can we insert a fragment ie multiple runs? --> 		
							<xsl:copy-of
							select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
										$bindingTraverserState,										
										$wmlPackage,
										$sourcePart,
										$customXmlDataStorageParts,
										string(w:sdtPr/w15:dataBinding/@w:storeItemID),
										string(w:sdtPr/w15:dataBinding/@w:xpath),
										string(w:sdtPr/w15:dataBinding/@w:prefixMappings),
										w:sdtPr,
										$parent,
										$child,
										$multiLine, $bookmarkIdCounter)" />
				  		</xsl:otherwise>  		
				  	</xsl:choose>    
			     </w:sdtContent>
			</xsl:variable>

<!--   			
			<xsl:variable name="dummy"
				select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.logXml( xalan:nodeset($content) )" />  	
  	 -->		
  			
			<xsl:copy>
			
				<!--  if fragment contains w:hyperlink, then remove stuff from sdtPr -->
				<w:sdtPr>
				     <xsl:apply-templates select="w:sdtPr">
						<xsl:with-param name="content" select="xalan:nodeset($content)"/>
						<xsl:with-param name="ownContent" select="true()"/>
					</xsl:apply-templates>
				</w:sdtPr>
			     
			     <xsl:if test="w:stdEndPr">
			     	<xsl:copy-of select="w:sdtEndPr"/>
		     	</xsl:if>
			
				<xsl:copy-of select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.placeholderContent(
								$wmlPackage, w:sdtPr, xalan:nodeset($content))"/>			     
			</xsl:copy>  		  	
			
					
  		</xsl:when>

        <xsl:when test="w:sdtPr/w:dataBinding and not(w:sdtPr/w:richText) and not(w:sdtPr/w:docPartGallery)">
            <!--  honour w:dataBinding -->
            
            <xsl:variable name="content">
                 <w:sdtContent>
                    <xsl:variable name="multiLine" select="w:sdtPr/w:text/@w:multiLine='1' or w:sdtPr/w:text/@w:multiLine='true' or w:sdtPr/w:text/@w:multiLine='yes'" /> 
                    
                    <xsl:choose>
                        <xsl:when test="w:sdtContent/w:tbl">
                            <w:tbl>
                                <xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tblPr"/>
                                <xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tblGrid"/>
                                <w:tr>
                                    <xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tr[1]/w:trPr"/>
                                    <w:tc>
                                        <xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tr[1]/w:tc[1]/w:tcPr"/>
                                        <w:p>
                                            <xsl:copy-of select="w:sdtContent/w:tbl[1]/w:tr[1]/w:tc[1]/w:p[1]/w:pPr"/>
                                            
                                            <xsl:copy-of
                                            select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
                                                        $bindingTraverserState,                                     
                                                        $wmlPackage,
                                                        $sourcePart,
                                                        $customXmlDataStorageParts,
                                                        string(w:sdtPr/w:dataBinding/@w:storeItemID),
                                                        string(w:sdtPr/w:dataBinding/@w:xpath),
                                                        string(w:sdtPr/w:dataBinding/@w:prefixMappings),
                                                        w:sdtPr,
                                                        $parent,
                                                        $child,
                                                        $multiLine, $bookmarkIdCounter)" />
                                        </w:p>
                                    </w:tc>
                                </w:tr>
                            </w:tbl>
                        </xsl:when>                     
                        <xsl:when test="w:sdtContent/w:tr">
                            <w:tr>
                                <xsl:copy-of select="w:sdtContent/w:tr[1]/w:trPr"/>
                                <w:tc>
                                    <xsl:copy-of select="w:sdtContent/w:tr[1]/w:tc[1]/w:tcPr"/>
                                    <w:p>
                                        <xsl:copy-of select="w:sdtContent/w:tr[1]/w:tc[1]/w:p[1]/w:pPr"/>
                                        
                                        <xsl:copy-of
                                        select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
                                                    $bindingTraverserState,                                     
                                                    $wmlPackage,
                                                    $sourcePart,
                                                    $customXmlDataStorageParts,
                                                    string(w:sdtPr/w:dataBinding/@w:storeItemID),
                                                    string(w:sdtPr/w:dataBinding/@w:xpath),
                                                    string(w:sdtPr/w:dataBinding/@w:prefixMappings),
                                                    w:sdtPr,
                                                    $parent,
                                                    $child,
                                                    $multiLine, $bookmarkIdCounter)" />
                                    </w:p>
                                </w:tc>
                            </w:tr>
                        </xsl:when>                     
                        <xsl:when test="w:sdtContent/w:tc">
                            <w:tc>
                                <!--  preserve existing w:tcPr -->
                                <xsl:copy-of select="w:sdtContent/w:tc[1]/w:tcPr"/>
                                <w:p>
                                    <!--  preserve existing w:pPr -->
                                    <xsl:copy-of select="w:sdtContent/w:tc[1]/w:p[1]/w:pPr"/>
                                    
                                    <!--  create runs -->
                                    <xsl:copy-of
                                    select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
                                                $bindingTraverserState,                                     
                                                $wmlPackage,
                                                $sourcePart,
                                                $customXmlDataStorageParts,
                                                string(w:sdtPr/w:dataBinding/@w:storeItemID),
                                                string(w:sdtPr/w:dataBinding/@w:xpath),
                                                string(w:sdtPr/w:dataBinding/@w:prefixMappings),
                                                w:sdtPr,
                                                $parent,
                                                $child,
                                                $multiLine, $bookmarkIdCounter)" />
                                </w:p>
                            </w:tc>
                        </xsl:when>                     
                        <xsl:when test="w:sdtContent/w:p">
                            <w:p>
                                <!--  preserve existing w:pPr -->
                                <xsl:copy-of select="w:sdtContent/w:p[1]/w:pPr"/>
                                
                                <!--  create runs -->
                                <xsl:copy-of
                                select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
                                            $bindingTraverserState,                                     
                                            $wmlPackage,
                                            $sourcePart,
                                            $customXmlDataStorageParts,
                                            string(w:sdtPr/w:dataBinding/@w:storeItemID),
                                            string(w:sdtPr/w:dataBinding/@w:xpath),
                                            string(w:sdtPr/w:dataBinding/@w:prefixMappings),
                                            w:sdtPr,
                                            $parent,
                                            $child,
                                            $multiLine, $bookmarkIdCounter)" />
                            </w:p>
                        </xsl:when>
                        <xsl:otherwise>  <!--  run level --> 
                            <!--  can we insert a fragment ie multiple runs? -->        
                            <xsl:copy-of
                            select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.xpathGenerateRuns(
                                        $bindingTraverserState,                                     
                                        $wmlPackage,
                                        $sourcePart,
                                        $customXmlDataStorageParts,
                                        string(w:sdtPr/w:dataBinding/@w:storeItemID),
                                        string(w:sdtPr/w:dataBinding/@w:xpath),
                                        string(w:sdtPr/w:dataBinding/@w:prefixMappings),
                                        w:sdtPr,
                                        $parent,
                                        $child,
                                        $multiLine, $bookmarkIdCounter)" />
                        </xsl:otherwise>        
                    </xsl:choose>    
                 </w:sdtContent>
            </xsl:variable>

<!--            
            <xsl:variable name="dummy"
                select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.logXml( xalan:nodeset($content) )" />    
     -->        
            
            <xsl:copy>
            
                <!--  if fragment contains w:hyperlink, then remove stuff from sdtPr -->
                <w:sdtPr>
	                 <xsl:apply-templates select="w:sdtPr">
	                    <xsl:with-param name="content" select="xalan:nodeset($content)"/>
						<xsl:with-param name="ownContent" select="true()"/>
	                </xsl:apply-templates>
                </w:sdtPr>
                 
                 <xsl:if test="w:stdEndPr">
                    <xsl:copy-of select="w:sdtEndPr"/>
                </xsl:if>
            
                <xsl:copy-of select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.placeholderContent(
								$wmlPackage, w:sdtPr, xalan:nodeset($content))"/>                 
            </xsl:copy>             
            
                    
        </xsl:when>
  		
  		
  		<xsl:otherwise> <!--  no w:dataBinding, or one spec says to ignore -->  		
			<xsl:variable name="dummy3"
				select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.log( 
							concat(' processing contents only of ', string(w:sdtPr/w:tag/@w:val) ) )" />  	
		    <xsl:copy>
			    <xsl:copy-of select="w:sdtPr"/>	<!--  avoid template match="w:sdtPr" -->	    
		      	<xsl:apply-templates select="w:sdtContent"/>
		    </xsl:copy>  		
  		</xsl:otherwise>  		
  	</xsl:choose>    
  </xsl:template>


  <!-- CR-058 D5: a w:storeItemID that named no part, resolved to the part the XPath fits, is written
       as Word's save writes it. Reached where the w:sdtPr goes through its template (the text and
       date branches); a branch that copies w:sdtPr whole keeps the ID as it was. -->
  <xsl:template match="w:dataBinding/@w:storeItemID | w15:dataBinding/@w:storeItemID">
    <xsl:attribute name="w:storeItemID">
      <xsl:value-of select="java:org.docx4j.model.datastorage.StoreItemResolver.resolvedStoreItemId(
      						$customXmlDataStorageParts, string(.), string(../@w:xpath), string(../@w:prefixMappings))"/>
    </xsl:attribute>
  </xsl:template>

  <xsl:template match="w:sdtPr">  
  	<xsl:param name="content"></xsl:param>
  	<!-- true where $content is this control's generated content (a bound text or date control), so a
  	     placeholder run in it is the control's own and gets CR-063's treatment; false where $content
  	     is template content (a condition's) whose placeholder runs belong to nested controls -->
  	<xsl:param name="ownContent" select="false()"/>
  	
		<xsl:variable name="dummy"
	select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.log( string(w:tag/@w:val) )" />  	
  	
  	<xsl:choose>
  		<xsl:when test="$content and count($content//w:hyperlink)>0">
		  <!-- A content control with SdtPr w:dataBinding and w:text
			   which contains a w:hyperlink will prevent Word 2007 from
			   opening the docx, so if there is a w:hyperlink,
			   make sure  w:dataBinding and w:text are not present.  -->
			<xsl:variable name="dummy2"
			    select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.log( '.. stripping w:dataBinding and w:text' )" />  	
  			<xsl:apply-templates  mode="word2007hyperlinkfix" />
  		</xsl:when>
  		<xsl:when test="$content and count($content//w:rStyle[@w:val = 'PlaceholderText' ])>0">
  			<!--  If the sdt content contains <w:rStyle w:val="PlaceholderText"/> add w:showingPlcHdr
  			
  				  RemovalHandler will use w:showingPlcHdr to retain this sdt in the Quantifier.ALL_BUT_PLACEHOLDERS case.
  				  
  				  RemovalHandler could just check for this rStyle value directly, but w:showingPlcHdr is more correct
  				  (since in the future we could support placeholders which have some different stylename)
  			
  			 -->
	        <w:showingPlcHdr/>
	        <!-- CR-063 D10: the main styles part holds Placeholder Text (else Word drops the style on opening) -->
	        <xsl:copy-of select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.placeholderStyle($wmlPackage)"/>
	        <xsl:choose>
	        	<xsl:when test="$ownContent">
	        		<!-- CR-063 D2 to D4: the entry the control shows, named in w:placeholder (the one it names
	        		     where the glossary holds it; else, for a text control, Word's default entry, added to
	        		     the glossary where missing); the content is replaced by the entry's where this sdt is
	        		     written (placeholderContent) -->
	        		<xsl:copy-of select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.placeholderReference(
	        						$wmlPackage, ., $content)"/>
	        		<xsl:apply-templates select="@*|node()[not(self::w:placeholder) and not(self::w:showingPlcHdr)]"/>
	        	</xsl:when>
	        	<xsl:otherwise>
	        		<xsl:apply-templates select="@*|node()[not(self::w:showingPlcHdr)]"/>
	        	</xsl:otherwise>
	        </xsl:choose>
  		</xsl:when>
  		<xsl:otherwise>
		    <xsl:apply-templates select="@*|node()">
		    	<xsl:with-param name="content" select="$content"/>
		    </xsl:apply-templates>
  		</xsl:otherwise>
  	</xsl:choose>
  	
  </xsl:template>

  <!-- A bound drop-down list or combo box: the content shows the item whose value was bound (its
       display text, ListControls.displayTextFor in xpathGenerateRuns), and the list gets the
       w:lastValue Word's save writes, the bound value the shown text stands for (measured in Word
       365, 2026-10-22). Reached only from the w:sdtPr template above, with the generated content;
       not when the content is the restored placeholder (that branch passes no content). -->
  <xsl:template match="w:sdtPr/w:dropDownList | w:sdtPr/w:comboBox">
  	<xsl:param name="content"></xsl:param>
    <xsl:copy>
      <xsl:apply-templates select="@*"/>
      <xsl:if test="$content and string-length(normalize-space(string($content))) &gt; 0">
        <xsl:attribute name="w:lastValue">
          <xsl:value-of select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.listLastValue(., string($content))"/>
        </xsl:attribute>
      </xsl:if>
      <xsl:apply-templates select="node()"/>
    </xsl:copy>
  </xsl:template>
  
  <!-- 
          <w14:checkbox>
            <w14:checked w14:val="1"/>
            <w14:checkedState w14:val="2612" w14:font="MS Gothic"/>
            <w14:uncheckedState w14:val="2610" w14:font="MS Gothic"/>
          </w14:checkbox>
   -->
  <xsl:template match="w14:checked" >   
   
  	<xsl:variable name="attrval"><xsl:value-of select="java:org.docx4j.model.datastorage.BindingTraverserXSLT.w14CheckboxAttr(
						$customXmlDataStorageParts,
						../..)" /></xsl:variable>
	<w14:checked w14:val="{$attrval}"/>
  </xsl:template>

  <!-- Remove these if the sdt contains a w:hyperlink -->
  <xsl:template match="w:dataBinding" mode="word2007hyperlinkfix"/>  
  <xsl:template match="w:text"  mode="word2007hyperlinkfix"/>  
  <xsl:template match="/ | @*|node()" mode="word2007hyperlinkfix">
    <xsl:copy>
      <xsl:apply-templates select="@*|node()"/>
    </xsl:copy>
  </xsl:template>


  <!-- w:placeholder is kept (CR-063 D1): until 17.3.5 a template matched it here and dropped it,
       "so missing data does not result in Click here to enter text in Word"; an empty value now shows
       the placeholder the control names, from its glossary entry, as Word does. -->

  <!--  v3.3.0, allows us to keep track of cell width, 
        so imported bare XHTML images can be scaled if necessary  -->
  <xsl:template match="w:tc">  
  
  <xsl:variable name="tc" select="." />
  
  <xsl:variable name="dummy"
	select="java:org.docx4j.model.datastorage.BindingTraverserState.enteredTc( $bindingTraverserState, $tc )" />  	

    <xsl:copy>
      <xsl:apply-templates select="@*|node()"/>
    </xsl:copy>

  <xsl:variable name="dummy2"
	select="java:org.docx4j.model.datastorage.BindingTraverserState.exitedTc( $bindingTraverserState )" />  	
      
  </xsl:template>

	<xsl:template match="w:tbl">

		<xsl:variable name="tbl" select="." />

		<xsl:variable name="dummy"
			select="java:org.docx4j.model.datastorage.BindingTraverserState.enteredTbl( $bindingTraverserState, $tbl )" />

		<xsl:copy>
			<xsl:apply-templates select="@*|node()" />
		</xsl:copy>

		<xsl:variable name="dummy2"
			select="java:org.docx4j.model.datastorage.BindingTraverserState.exitedTbl( $bindingTraverserState )" />

	</xsl:template>
   
</xsl:stylesheet>
