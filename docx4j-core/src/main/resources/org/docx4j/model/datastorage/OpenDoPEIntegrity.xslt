
<xsl:stylesheet xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
    xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
    xmlns:o="urn:schemas-microsoft-com:office:office"
    xmlns:v="urn:schemas-microsoft-com:vml"
    xmlns:WX="http://schemas.microsoft.com/office/word/2003/auxHint"
    xmlns:aml="http://schemas.microsoft.com/aml/2001/core"
    xmlns:w10="urn:schemas-microsoft-com:office:word"
    xmlns:w15="http://schemas.microsoft.com/office/word/2012/wordml" 
	xmlns:pkg="http://schemas.microsoft.com/office/2006/xmlPackage"		    
	xmlns:java="http://xml.apache.org/xalan/java" 
	xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
	xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
	xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"
	xmlns:xalan="http://xml.apache.org/xalan"
	xmlns:mc="http://schemas.openxmlformats.org/markup-compatibility/2006"
    version="1.0"
        exclude-result-prefixes="java w a o v WX aml w10 pkg wp pic mc">	
        

<xsl:output method="xml" encoding="utf-8" omit-xml-declaration="no" indent="yes" />

<xsl:param name="OpenDoPEIntegrity"/> <!-- select="'passed in'"-->	

  <xsl:template match="/ | @*|node()">
    <xsl:copy>
      <xsl:apply-templates select="@*|node()"/>
    </xsl:copy>
  </xsl:template>

  <xsl:template match="w:commentRangeStart">  
  	<xsl:choose>
  		<xsl:when test="java:org.docx4j.model.datastorage.OpenDoPEIntegrity.encountered(
										$OpenDoPEIntegrity,'commentRangeStart',
										string(@w:id) )" />
			<!--  Drop it -->										
  		<xsl:otherwise>   		
		    <xsl:copy>
		      <xsl:apply-templates select="@*|node()"/>
		    </xsl:copy>  		
  		</xsl:otherwise>  		
  	</xsl:choose>    
  </xsl:template>

  <xsl:template match="w:commentRangeEnd">  
  	<xsl:choose>
  		<xsl:when test="java:org.docx4j.model.datastorage.OpenDoPEIntegrity.encountered(
										$OpenDoPEIntegrity,'commentRangeEnd',
										string(@w:id) )" />
			<!--  Drop it -->										
  		<xsl:otherwise>   		
		    <xsl:copy>
		      <xsl:apply-templates select="@*|node()"/>
		    </xsl:copy>  		
  		</xsl:otherwise>  		
  	</xsl:choose>    
  </xsl:template>

  <xsl:template match="w:commentReference">  
  	<xsl:choose>
  		<xsl:when test="java:org.docx4j.model.datastorage.OpenDoPEIntegrity.encountered(
										$OpenDoPEIntegrity,'commentReference',
										string(@w:id) )" />
			<!--  Drop it -->										
  		<xsl:otherwise>   		
		    <xsl:copy>
		      <xsl:apply-templates select="@*|node()"/>
		    </xsl:copy>  		
  		</xsl:otherwise>  		
  	</xsl:choose>    
  </xsl:template>

  <xsl:template match="w:footnoteReference">  
  	<xsl:choose>
  		<xsl:when test="java:org.docx4j.model.datastorage.OpenDoPEIntegrity.encountered(
										$OpenDoPEIntegrity,'footnoteReference',
										string(@w:id) )" />
			<!--  Drop it -->										
  		<xsl:otherwise>   		
		    <xsl:copy>
		      <xsl:apply-templates select="@*|node()"/>
		    </xsl:copy>  		
  		</xsl:otherwise>  		
  	</xsl:choose>    
  </xsl:template>

  <xsl:template match="w:endnoteReference">  
  	<xsl:choose>
  		<xsl:when test="java:org.docx4j.model.datastorage.OpenDoPEIntegrity.encountered(
										$OpenDoPEIntegrity,'endnoteReference',
										string(@w:id) )" />
			<!--  Drop it -->										
  		<xsl:otherwise>   		
		    <xsl:copy>
		      <xsl:apply-templates select="@*|node()"/>
		    </xsl:copy>  		
  		</xsl:otherwise>  		
  	</xsl:choose>    
  </xsl:template>
  
    <!--  remove w15 repeats, so w:sdt structure encountered in bind.xslt is as expected.
          Not a repeating section OpenDoPEHandler marked w15:resultRepeatZero (its node set was
          empty): that one stays whole, its template item inside it, so that bind.xslt leaves it
          as Word shows a repeating section with no items (the identity template copies both). -->
    <xsl:template match="w:sdt[w:sdtPr/w15:repeatingSection][not(contains(string(w:sdtPr/w:tag/@w:val), 'w15:resultRepeatZero'))]" priority="5">
        <!--  keep contents only -->
        <xsl:apply-templates select="w:sdtContent/*"/>
    </xsl:template>

    <xsl:template match="w:sdt[w:sdtPr/w15:repeatingSectionItem][not(ancestor::w:sdt[contains(string(w:sdtPr/w:tag/@w:val), 'w15:resultRepeatZero')])]" priority="5">
        <!--  keep contents only -->
        <xsl:apply-templates select="w:sdtContent/*"/>
    </xsl:template>
  
  <!-- Integrity: w:tr/w:sdt must contain a w:tc (a row may not have zero cells)
  
       this matches an sdt surrounding a tc (with or without nested tables); the tc's own
       content is the w:tc template's business
  
   -->
  <xsl:template match="w:sdt[count(ancestor::w:tr)=count(ancestor::w:tbl) and count(ancestor::w:tc)=(count(ancestor::w:tbl)-1) ]">

    <!-- Whether the control as converted will hold a cell is told from the control as it stands
         (row-control-holds-no-cell, below).  So the control is asked, and then written once as it is converted
         (it was converted into a variable, counted, and copied out, as was each cell and control inside it:
         content nested deeply was copied once for each level around it). -->
    <xsl:variable name="noCell"><xsl:call-template name="row-control-holds-no-cell"/></xsl:variable>
  	<xsl:choose>

  		<xsl:when test="$noCell = 'yes'"> <!--  still need to do something, in spite of fixing the deepest already -->
  			<!-- converted all the same, for what converting it records (the comments and notes met), and not kept -->
  			<xsl:variable name="notKept">
				<xsl:apply-templates select="@*|node()"/>
  			</xsl:variable>
  			<w:sdt>
  				<xsl:copy-of select="w:sdtPr"/>
  				<w:sdtContent>
  					<w:tc>
						<xsl:copy-of select="./descendant::w:tcPr[1]" />
  						<w:p/>
  					</w:tc>
  				</w:sdtContent>
  			</w:sdt>
  		</xsl:when>
  		<xsl:otherwise>
		    <xsl:copy>
				<xsl:apply-templates select="@*|node()"/>
		    </xsl:copy>
  		</xsl:otherwise>
  	</xsl:choose>

  </xsl:template>

  <!-- Whether a control which the template above matches (the context node) will hold no cell once it is
       converted, and so is written with one: 'yes' or 'no'.  A w:tc is always written as a w:tc, and a control
       inside this one which that template matches too (it stands at the same depth of tables and of rows, with
       no cell between, and is not one of the two which are taken away) is written with a cell whatever it
       holds. -->
  <xsl:template name="row-control-holds-no-cell">
    <xsl:variable name="tables" select="count(ancestor::w:tbl)"/>
    <xsl:variable name="rows" select="count(ancestor::w:tr)"/>
    <xsl:choose>
      <xsl:when test="not(descendant::w:tc) and not(descendant::w:sdt[count(ancestor::w:tbl) = $tables][count(ancestor::w:tr) = $rows]
  				[not(w:sdtPr/w15:repeatingSection and not(contains(string(w:sdtPr/w:tag/@w:val), 'w15:resultRepeatZero')))]
  				[not(w:sdtPr/w15:repeatingSectionItem and not(ancestor::w:sdt[contains(string(w:sdtPr/w:tag/@w:val), 'w15:resultRepeatZero')]))])">yes</xsl:when>
      <xsl:otherwise>no</xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <!-- Integrity: a w:tc holds at least one block, and its last block, as Word reads it, is a w:p
       (docs/developer/word-table-rules.md, rules 1 and 2; measured 2026-10-22: Word looks through
       block-level controls and reads one branch of an mc:AlternateContent). Where it does not, an
       empty w:p is appended to the cell, after any wrapper, which is Word's own repair. A cell ending
       in a wrapped paragraph gets nothing. -->
  <xsl:template match="w:tc">

    <!-- What the cell will end with is worked out from the cell as it stands (ends-with-p, below), which knows
         what this stylesheet makes of each thing a cell holds; the cell's content is then written once, as it
         is converted.  Until 17.3.8 the converted content was held in a variable, looked at, and copied out, at
         every cell: content in a table nested in a table in a table was copied once for each cell around it,
         and the time went up with the cube of the nesting (tables 100 deep: 4 s).  Where the cell as it stands
         doesn't settle it ('unsure': it turns on whether a comment's range mark is one met before), the content
         is converted into a variable and looked at, as before. -->
  	<xsl:variable name="ends">
  		<xsl:call-template name="ends-with-p"><xsl:with-param name="nodes" select="node()"/></xsl:call-template>
  	</xsl:variable>

    <xsl:choose>
      <xsl:when test="$ends = 'unsure'">
        <xsl:variable name="results">
          <xsl:apply-templates select="@*|node()"/>
        </xsl:variable>
        <xsl:variable name="endsWithP">
          <xsl:call-template name="last-block-is-p"><xsl:with-param name="parent" select="xalan:nodeset($results)"/></xsl:call-template>
        </xsl:variable>
        <xsl:copy>
          <xsl:copy-of select="$results"/>
          <xsl:if test="$endsWithP != 'yes'"><w:p/></xsl:if>
        </xsl:copy>
      </xsl:when>
      <xsl:otherwise>
        <xsl:copy>
          <xsl:apply-templates select="@*|node()"/>
          <xsl:if test="$ends != 'yes'"><w:p/></xsl:if>
        </xsl:copy>
      </xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <!-- Whether a block-level content control (the context node) is one of the two this stylesheet takes away,
       leaving its content: 'yes' or 'no'.  The conditions are those of the two templates above which do it. -->
  <xsl:template name="sdt-is-unwrapped">
    <xsl:choose>
      <xsl:when test="w:sdtPr/w15:repeatingSection and not(contains(string(w:sdtPr/w:tag/@w:val), 'w15:resultRepeatZero'))">yes</xsl:when>
      <xsl:when test="w:sdtPr/w15:repeatingSectionItem and not(ancestor::w:sdt[contains(string(w:sdtPr/w:tag/@w:val), 'w15:resultRepeatZero')])">yes</xsl:when>
      <xsl:otherwise>no</xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <!-- Whether the content of a block-level content control which stays (the context node) will hold any element
       once it is converted: 'some', 'nothing', or 'unsure'.  Every element becomes an element, but for two
       kinds: a control which is taken away leaving its content (it becomes what its content becomes), and the
       mark of a comment's range or the reference of a comment or a note, which is dropped where one of its id
       was met before, which only the conversion knows.  So: 'some' where the content holds an element of any
       other kind; 'nothing' where it holds no element; else 'unsure'. -->
  <xsl:template name="sdt-content-yields">
    <xsl:variable name="unwrapped">
      <xsl:for-each select="w:sdtContent/w:sdt"><xsl:call-template name="sdt-is-unwrapped"/></xsl:for-each>
    </xsl:variable>
    <xsl:choose>
      <xsl:when test="w:sdtContent/*[not(self::w:sdt) and not(self::w:commentRangeStart) and not(self::w:commentRangeEnd)
      		and not(self::w:commentReference) and not(self::w:footnoteReference) and not(self::w:endnoteReference)]">some</xsl:when>
      <xsl:when test="contains($unwrapped, 'no')">some</xsl:when> <!-- a control which stays -->
      <xsl:when test="not(w:sdtContent/*)">nothing</xsl:when>
      <xsl:otherwise>unsure</xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <!-- Word's cell rule (docs/developer/word-table-rules.md, rule 2): a cell's last block, as Word
       reads it, is a w:p.

       What these sibling nodes (of a cell, or of something in it) will end with once this stylesheet has
       converted them: 'yes' when the last block among what they become is a w:p, looked through w:sdt and
       w:customXml; an mc:AlternateContent counts only when every branch does (Word checks the branch it reads;
       a spare paragraph after one it does not read is harmless); 'no' when the last block is anything else;
       'none' when they become no block at all; 'unsure' where that can't be told from the nodes as they stand
       (see sdt-content-yields). -->
  <xsl:template name="ends-with-p">
    <xsl:param name="nodes"/>
    <!-- one letter for each block: y, it ends with a w:p; n, it doesn't; a hyphen, it becomes no block; a
         question mark, it can't be told -->
    <xsl:variable name="each">
      <xsl:for-each select="$nodes[self::w:p or self::w:tbl or self::w:sdt or self::w:customXml or self::mc:AlternateContent]">
        <xsl:call-template name="block-ends-with-p"/>
      </xsl:for-each>
    </xsl:variable>
    <xsl:variable name="blocks" select="translate($each, '-', '')"/>
    <xsl:variable name="last" select="substring($blocks, string-length($blocks))"/>
    <xsl:choose>
      <xsl:when test="contains($each, '?')">unsure</xsl:when>
      <xsl:when test="$last = 'y'">yes</xsl:when>
      <xsl:when test="$last = 'n'">no</xsl:when>
      <xsl:otherwise>none</xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <!-- The letter for one block (the context node): see ends-with-p -->
  <xsl:template name="block-ends-with-p">
    <xsl:choose>
      <xsl:when test="self::w:p">y</xsl:when>
      <xsl:when test="self::w:tbl">n</xsl:when>
      <xsl:when test="self::w:customXml">
        <!-- it stays; what it holds decides -->
        <xsl:variable name="inside">
          <xsl:call-template name="ends-with-p"><xsl:with-param name="nodes" select="node()"/></xsl:call-template>
        </xsl:variable>
        <xsl:choose><xsl:when test="$inside = 'yes'">y</xsl:when><xsl:when test="$inside = 'unsure'">?</xsl:when><xsl:otherwise>n</xsl:otherwise></xsl:choose>
      </xsl:when>
      <xsl:when test="self::mc:AlternateContent">
        <!-- it stays; every branch must end with a w:p -->
        <xsl:variable name="branches">
          <xsl:for-each select="mc:Choice|mc:Fallback">
            <xsl:variable name="branch">
              <xsl:call-template name="ends-with-p"><xsl:with-param name="nodes" select="node()"/></xsl:call-template>
            </xsl:variable>
            <xsl:choose><xsl:when test="$branch = 'yes'"/><xsl:when test="$branch = 'unsure'">?</xsl:when><xsl:otherwise>x</xsl:otherwise></xsl:choose>
          </xsl:for-each>
        </xsl:variable>
        <xsl:choose>
          <xsl:when test="contains($branches, '?')">?</xsl:when>
          <xsl:when test="string-length($branches) = 0">y</xsl:when>
          <xsl:otherwise>n</xsl:otherwise>
        </xsl:choose>
      </xsl:when>
      <xsl:when test="self::w:sdt">
        <xsl:variable name="unwrapped"><xsl:call-template name="sdt-is-unwrapped"/></xsl:variable>
        <xsl:choose>
          <xsl:when test="$unwrapped = 'yes'">
            <!-- the control goes and its content's elements stand in its place: their blocks are the cell's -->
            <xsl:variable name="inside">
              <xsl:call-template name="ends-with-p"><xsl:with-param name="nodes" select="w:sdtContent/*"/></xsl:call-template>
            </xsl:variable>
            <xsl:choose><xsl:when test="$inside = 'yes'">y</xsl:when><xsl:when test="$inside = 'no'">n</xsl:when><xsl:when test="$inside = 'unsure'">?</xsl:when><xsl:otherwise>-</xsl:otherwise></xsl:choose>
          </xsl:when>
          <xsl:otherwise>
            <!-- the control stays: what its content ends with decides.  Where its content has no block, it turns
                 on which template writes the control, which goes by where the control stands.  The one for a
                 control in a cell (the last of this stylesheet) gives a control left with no element a w:p; it
                 takes no control under a w:p, so in a table in a text box (w:txbxContent, in a run) a control
                 with nothing in it is left so, and the cell doesn't end with a w:p.  The one for a control in a
                 row takes a control here only in a table with rows or tables out of place; it writes a control
                 which holds no cell with a cell alone, which is no block. -->
            <xsl:variable name="inside">
              <xsl:call-template name="ends-with-p"><xsl:with-param name="nodes" select="w:sdtContent/node()"/></xsl:call-template>
            </xsl:variable>
            <xsl:variable name="writtenBy">
              <xsl:choose>
                <xsl:when test="count(ancestor::w:tc)=count(ancestor::w:tbl) and count(ancestor::w:p)=0">in-cell</xsl:when>
                <xsl:when test="count(ancestor::w:tr)=count(ancestor::w:tbl) and count(ancestor::w:tc)=(count(ancestor::w:tbl)-1)">in-row</xsl:when>
                <xsl:otherwise>copied</xsl:otherwise>
              </xsl:choose>
            </xsl:variable>
            <xsl:variable name="noCell">
              <xsl:if test="$writtenBy = 'in-row'"><xsl:call-template name="row-control-holds-no-cell"/></xsl:if>
            </xsl:variable>
            <xsl:choose>
              <xsl:when test="$noCell = 'yes'">n</xsl:when>
              <xsl:when test="$inside = 'yes'">y</xsl:when>
              <xsl:when test="$inside = 'no'">n</xsl:when>
              <xsl:when test="$inside = 'unsure'">?</xsl:when>
              <xsl:when test="$writtenBy = 'in-cell'">
                <xsl:variable name="yields"><xsl:call-template name="sdt-content-yields"/></xsl:variable>
                <xsl:choose><xsl:when test="$yields = 'nothing'">y</xsl:when><xsl:when test="$yields = 'some'">n</xsl:when><xsl:otherwise>?</xsl:otherwise></xsl:choose>
              </xsl:when>
              <xsl:otherwise>n</xsl:otherwise> <!-- copied, with no block in it -->
            </xsl:choose>
          </xsl:otherwise>
        </xsl:choose>
      </xsl:when>
    </xsl:choose>
  </xsl:template>

  <!-- Word's cell rule (docs/developer/word-table-rules.md, rule 2): a cell's last block, as Word
       reads it, is a w:p. 'yes' when the last block child of $parent is a w:p, looked through w:sdt
       and w:customXml; an mc:AlternateContent counts only when every branch does (Word checks the
       branch it reads; a spare paragraph after one it does not read is harmless). 'no' with no block. -->
  <xsl:template name="last-block-is-p">
    <xsl:param name="parent"/>
    <xsl:variable name="blocks" select="$parent/w:p|$parent/w:tbl|$parent/w:sdt|$parent/w:customXml|$parent/mc:AlternateContent"/>
    <xsl:variable name="last" select="$blocks[last()]"/>
    <xsl:choose>
      <xsl:when test="not($last)">no</xsl:when>
      <xsl:when test="$last/self::w:p">yes</xsl:when>
      <xsl:when test="$last/self::w:sdt">
        <xsl:call-template name="last-block-is-p"><xsl:with-param name="parent" select="$last/w:sdtContent"/></xsl:call-template>
      </xsl:when>
      <xsl:when test="$last/self::w:customXml">
        <xsl:call-template name="last-block-is-p"><xsl:with-param name="parent" select="$last"/></xsl:call-template>
      </xsl:when>
      <xsl:when test="$last/self::mc:AlternateContent">
        <xsl:variable name="failing">
          <xsl:for-each select="$last/mc:Choice|$last/mc:Fallback">
            <xsl:variable name="branch"><xsl:call-template name="last-block-is-p"><xsl:with-param name="parent" select="."/></xsl:call-template></xsl:variable>
            <xsl:if test="$branch != 'yes'">x</xsl:if>
          </xsl:for-each>
        </xsl:variable>
        <xsl:choose>
          <xsl:when test="string-length($failing) = 0">yes</xsl:when>
          <xsl:otherwise>no</xsl:otherwise>
        </xsl:choose>
      </xsl:when>
      <xsl:otherwise>no</xsl:otherwise>
    </xsl:choose>
  </xsl:template>
  
  
  
  <!-- Integrity: w:tc/w:sdt must be non-empty  
  
       this matches a block level sdt inside a tc (whether or not the table is nested)
       
       Only an sdt left with no content at all is populated; what the cell ends with is the w:tc
       template's business (until 17.3.4 this padded every sdt in a cell with no w:p inside it,
       a nested table in a control among them, which Word does not ask for).
  
   -->
  <xsl:template match="w:sdt[count(ancestor::w:tc)=count(ancestor::w:tbl) and count(ancestor::w:p)=0 ]">

    <!-- Whether the control will be left with no content is told from the control as it stands
         (sdt-content-yields); it is then written once, as it is converted.  Where that can't be told ('unsure'),
         it is converted into a variable and looked at, as it always was until 17.3.8. -->
    <xsl:variable name="yields"><xsl:call-template name="sdt-content-yields"/></xsl:variable>

    <xsl:choose>

  		<xsl:when test="$yields = 'some'">
		    <xsl:copy>
				<xsl:apply-templates select="@*|node()"/>
		    </xsl:copy>
  		</xsl:when>

  		<xsl:when test="$yields = 'nothing'"> <!--  still need to do something, in spite of fixing the deepest already -->
  			<w:sdt>
  				<xsl:copy-of select="w:sdtPr"/>
  				<w:sdtContent>
  						<w:p/>
  				</w:sdtContent>
  			</w:sdt>
  		</xsl:when>

  		<xsl:otherwise>
  		  <!--  apply fix if necessary to deepest first -->
  			<xsl:variable name="results">
				<xsl:apply-templates select="@*|node()"/>
  			</xsl:variable>
  			<xsl:choose>
  				<xsl:when test="count(xalan:nodeset($results)/w:sdtContent/*)=0">
  					<w:sdt>
  						<xsl:copy-of select="w:sdtPr"/>
  						<w:sdtContent>
  								<w:p/>
  						</w:sdtContent>
  					</w:sdt>
  				</xsl:when>
  				<xsl:otherwise>
				    <xsl:copy>
				      <xsl:copy-of select="$results"/>
				    </xsl:copy>
  				</xsl:otherwise>
  			</xsl:choose>
  		</xsl:otherwise>
  	</xsl:choose>

  </xsl:template>

</xsl:stylesheet>
