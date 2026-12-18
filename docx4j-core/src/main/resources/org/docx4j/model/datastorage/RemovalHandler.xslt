<?xml version="1.0" encoding="UTF-8"?>
<!--
 ! Copyright 2011 Plutext Pty Ltd and individual contributors.
 !
 ! Licensed under the Apache License, Version 2.0 (the "License");
 ! you may not use this file except in compliance with the License.
 ! You may obtain a copy of the License at
 !
 !     http://www.apache.org/licenses/LICENSE-2.0
 !
 ! Unless required by applicable law or agreed to in writing, software
 ! distributed under the License is distributed on an "AS IS" BASIS,
 ! WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 ! See the License for the specific language governing permissions and
 ! limitations under the License.
 !-->
<xsl:stylesheet version="1.0" xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
  xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
  xmlns:aml="http://schemas.microsoft.com/aml/2001/core"
  xmlns:java="http://xml.apache.org/xalan/java"
  xmlns:o="urn:schemas-microsoft-com:office:office"
  xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"
  xmlns:pkg="http://schemas.microsoft.com/office/2006/xmlPackage"
  xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
  xmlns:v="urn:schemas-microsoft-com:vml"
  xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
  xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
  xmlns:WX="http://schemas.microsoft.com/office/word/2003/auxHint"
  xmlns:w10="urn:schemas-microsoft-com:office:word"
	xmlns:xalan="http://xml.apache.org/xalan"  
  xmlns:mc="http://schemas.openxmlformats.org/markup-compatibility/2006"
  exclude-result-prefixes="a aml java o pic pkg r v w wp WX w10 mc">

  <xsl:param name="all" select="false" /> <!-- keep contents (unless empty since this triggers that), but remove sdt -->
  <xsl:param name="all_but_placeholders" select="false" />
  <xsl:param name="all_but_placeholders_content" select="false" />
  <xsl:param name="types" select="'repeat condition'" />

  <xsl:output indent="yes" omit-xml-declaration="no" standalone="yes" />

  <xsl:param name="xpath" select="$all or $all_but_placeholders or $all_but_placeholders_content or contains($types, 'xpath')" />
  <xsl:param name="empty" select="$xpath or contains($types, 'empty')" /> <!--  by default, SDTs which are considered empty are removed, INCLUDING CONTENTS  -->
  <xsl:param name="repeat" select="$all or $all_but_placeholders or $all_but_placeholders_content or contains($types, 'repeat')" />
  <xsl:param name="condition" select="$all or $all_but_placeholders or $all_but_placeholders_content or contains($types, 'condition')" />

  <xsl:template match="/ | @* | node()">
    <xsl:copy>
      <xsl:apply-templates select="@* | node()" />
    </xsl:copy>
  </xsl:template>
  
  <!-- 
  
	  NOTE: The location path //para[1] does not mean the same as the location path /descendant::para[1]. 
	  
	             //para[1] selects all descendant para elements that are the first para children of their parents.
	  /descendant::para[1] selects the first descendant para element; 
   -->

  <!-- What becomes of a w:sdt (the context node), as one word.  The conditions are tried in this order, and the
       first which holds decides:

         unwrap        the control goes, its content stays (processed in its turn)
         copy          the control stays as it is, content and all (nothing in it is processed)
         copy-content  the control goes, its content stays as it is (nothing in it is processed)
         empty         a bound control with no text: it goes with its content, but for a cell, a drawing, an altChunk
         gone          a repeat of no rows or a condition which doesn't hold: it goes with its content, but for its cells
         keep          the control stays, its content processed

       The w:sdt template acts on it; the w:tc template asks it too, to know what a cell will end with. -->
  <xsl:template name="sdt-action">
    <xsl:choose>

       <!--  picture content control: need this special case, since contains no w:t
             and we have a test sensitive to w:t below -->
      <xsl:when
        test="count(w:sdtPr/w:picture)=1 and $xpath and contains(w:sdtPr/w:tag/@w:val, 'od:xpath=')">unwrap</xsl:when>
      <xsl:when test="$all and (count(w:sdtPr/w:picture)=1) ">unwrap</xsl:when>
      <xsl:when test="count(w:sdtPr/w:picture)=1 ">copy</xsl:when>
      <xsl:when test="$xpath and contains(string(w:sdtPr/w:tag/@w:val), 'od:Handler=picture')">unwrap</xsl:when>

      <!--  @since 6.1.0 keep placeholder sdt -->
      <xsl:when test="$all_but_placeholders and (count(w:sdtPr/w:showingPlcHdr)=1)">copy</xsl:when>

      <!--  @since 6.1.0 keep placeholder sdt's content -->
      <xsl:when test="$all_but_placeholders_content and (count(w:sdtPr/w:showingPlcHdr)=1)">copy-content</xsl:when>

      <!-- if we are to remove SDTs referencing empty XML nodes, remove the resulting element entirely
           EXCEPT for a tc, which we keep.  Consider a parameter which allows for the tc to be removed? -->
      <xsl:when
        test="$empty and contains(w:sdtPr/w:tag/@w:val, 'od:xpath=') and string(w:sdtContent//w:t) = ''">empty</xsl:when>

      <xsl:when
        test="$repeat and contains(w:sdtPr/w:tag/@w:val, 'od:resultRepeatZero=')
            or $condition and contains(w:sdtPr/w:tag/@w:val, 'od:resultConditionFalse=')
            " >gone</xsl:when>

      <!--  @since 3.3.0 -->
      <xsl:when test="$all">unwrap</xsl:when>

      <!--  excluded when key 'xpath' is used -->
      <xsl:when
        test="($xpath and contains(w:sdtPr/w:tag/@w:val, 'od:xpath='))
            or ($xpath and contains(w:sdtPr/w:tag/@w:val, 'od:ContentType='))
            or ($xpath and contains(w:sdtPr/w:tag/@w:val, 'od:progid='))
            ">unwrap</xsl:when>

      <xsl:when
        test="$condition and contains(w:sdtPr/w:tag/@w:val, 'od:condition=')">unwrap</xsl:when>

      <!--  excluded by Quantifier.DEFAULT, or when key 'repeat' is used -->
      <xsl:when
        test="($repeat and contains(w:sdtPr/w:tag/@w:val, 'od:repeat='))
            or ($repeat and contains(w:sdtPr/w:tag/@w:val, 'od:rptd='))
            or ($repeat and contains(w:sdtPr/w:tag/@w:val, 'w15:resultRepeatZero='))
            ">unwrap</xsl:when>

      <xsl:otherwise>keep</xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <xsl:template match="w:sdt">
    <xsl:variable name="action"><xsl:call-template name="sdt-action"/></xsl:variable>
    <xsl:choose>

      <xsl:when test="$action = 'unwrap'">
        <xsl:apply-templates select="w:sdtContent/node()" />
      </xsl:when>

      <xsl:when test="$action = 'copy'">
        <xsl:copy-of select="."/>
      </xsl:when>

      <xsl:when test="$action = 'copy-content'">
        <xsl:copy-of select="./w:sdtContent/node()"/>
      </xsl:when>

      <xsl:when test="$action = 'empty'">

		  <!--  A normal bind can be wrapped around a tc (!); assume nothing more complex -->
          	<xsl:if test="./descendant::w:tc">
          		<w:tc>
					<xsl:copy-of select="./descendant::w:tcPr[1]" />
					<w:p />
          		</w:tc>
          	</xsl:if>

            <!-- If there is drawing only -->
			<xsl:if test="./descendant::w:drawing">
				<w:p>
					<w:pPr />
					<w:r>
						<w:drawing>
							<xsl:copy-of select="./descendant::wp:inline[1]" />
						</w:drawing>
					</w:r>
				</w:p>
			</xsl:if>

            <!-- altChunk eg processed Flat OPC XML-->
            <xsl:if test="./descendant::w:altChunk">
                 <xsl:copy-of select="./descendant::w:altChunk[1]" />
            </xsl:if>

      </xsl:when>

      <xsl:when test="$action = 'gone'">

		  <!--  A cell-level control leaves its cells, each emptied (its tcPr and an empty paragraph): every cell
		        of the row it stands in, however deep in the control (in a nested control or a w:customXml), but
		        not a cell of a table inside it.  A cell-level mc:AlternateContent among them stays, each branch
		        with its own cells, emptied.  A block- or row-level control leaves nothing.  Until 17.3.10 one
		        cell, with the first cell's tcPr, was written in place of them all, and the row was a cell
		        short for each other one.  (OpenDoPEHandler has usually emptied the control already, in the
		        same shape: emptyKeepingTableShape.) -->
          <!-- a cell of the control's own row has as many w:tr and w:tc around it as the control has -->
          <xsl:variable name="rows" select="count(ancestor::w:tr)" />
          <xsl:variable name="cells" select="count(ancestor::w:tc)" />
          <xsl:variable name="branches" select="count(ancestor::mc:AlternateContent)" />
          <xsl:apply-templates mode="emptied" select="
              .//w:tc[count(ancestor::w:tr) = $rows and count(ancestor::w:tc) = $cells
                      and count(ancestor::mc:AlternateContent) = $branches]
            | .//mc:AlternateContent[count(ancestor::w:tr) = $rows and count(ancestor::w:tc) = $cells
                                     and count(ancestor::mc:AlternateContent) = $branches]
                                    [.//w:tc[count(ancestor::w:tr) = $rows and count(ancestor::w:tc) = $cells]]" />

      </xsl:when>

      <xsl:otherwise>
        <xsl:copy>
          <xsl:apply-templates select="@* | node()" />
        </xsl:copy>
      </xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <!-- A cell a control which goes leaves: its properties, and an empty paragraph -->
  <xsl:template match="w:tc" mode="emptied">
    <xsl:copy>
      <xsl:copy-of select="@* | w:tcPr" />
      <w:p />
    </xsl:copy>
  </xsl:template>

  <!-- A cell-level mc:AlternateContent such a control leaves: each branch with the cells of its row, emptied -->
  <xsl:template match="mc:AlternateContent" mode="emptied">
    <xsl:copy>
      <xsl:copy-of select="@*" />
      <xsl:for-each select="mc:Choice | mc:Fallback">
        <xsl:copy>
          <xsl:copy-of select="@*" />
          <xsl:apply-templates mode="emptied" select=".//w:tc[count(ancestor::w:tr) = count(current()/ancestor::w:tr)
              and count(ancestor::w:tc) = count(current()/ancestor::w:tc)
              and count(ancestor::mc:AlternateContent) = count(current()/ancestor::mc:AlternateContent)]" />
        </xsl:copy>
      </xsl:for-each>
    </xsl:copy>
  </xsl:template>


	<!--  Ensure tc has content, and ends with a w:p as Word reads it (docs/developer/word-table-rules.md,
	      rules 1 and 2; cf OpenDoPEIntegrity.xslt's).
	      Although we do something similar in OpenDoPEIntegrity, removing od:resultRepeatZero
	      or od:resultConditionFalse w:sdt via this stylesheet might mean that content is now gone.

	      Whether the cell will end with a w:p is worked out from the cell as it stands (ends-with-p, below), which
	      knows what this stylesheet makes of each thing a cell holds; the cell's content is then written once, as
	      it is converted.  Until 17.3.8 the converted content was held in a variable, looked at, and copied out,
	      at every cell and every row: content in a table nested in a table in a table was copied once for each
	      cell and row around it, and the time went up with the cube of the nesting (tables 100 deep: 5.7 s). -->
	<xsl:template match="w:tc">

		<xsl:variable name="endsWithP">
			<xsl:call-template name="ends-with-p"><xsl:with-param name="nodes" select="node()"/></xsl:call-template>
		</xsl:variable>

		<xsl:copy>
			<xsl:apply-templates select="@*|node()" />
			<xsl:if test="$endsWithP != 'yes'"><w:p /></xsl:if>
		</xsl:copy>

	</xsl:template>

  <!-- Word's cell rule (docs/developer/word-table-rules.md, rule 2): a cell's last block, as Word
       reads it, is a w:p.

       What these sibling nodes will end with once this stylesheet has converted them (or, with $asIs, as they
       stand: content the stylesheet copies without converting): 'yes' when the last block among what they become
       is a w:p, looked through w:sdt and w:customXml; an mc:AlternateContent counts only when every branch does
       (Word checks the branch it reads; a spare paragraph after one it does not read is harmless); 'no' when the
       last block is anything else; 'none' when they become no block at all. -->
  <xsl:template name="ends-with-p">
    <xsl:param name="nodes"/>
    <xsl:param name="asIs" select="false()"/>
    <!-- one letter for each block: y, it ends with a w:p; n, it doesn't; a hyphen, it becomes no block -->
    <xsl:variable name="each">
      <xsl:for-each select="$nodes[self::w:p or self::w:tbl or self::w:sdt or self::w:customXml or self::mc:AlternateContent]">
        <xsl:call-template name="block-ends-with-p"><xsl:with-param name="asIs" select="$asIs"/></xsl:call-template>
      </xsl:for-each>
    </xsl:variable>
    <xsl:variable name="blocks" select="translate($each, '-', '')"/>
    <xsl:variable name="last" select="substring($blocks, string-length($blocks))"/>
    <xsl:choose>
      <xsl:when test="$last = 'y'">yes</xsl:when>
      <xsl:when test="$last = 'n'">no</xsl:when>
      <xsl:otherwise>none</xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <!-- The letter for one block (the context node): see ends-with-p -->
  <xsl:template name="block-ends-with-p">
    <xsl:param name="asIs" select="false()"/>
    <xsl:choose>
      <xsl:when test="self::w:p">y</xsl:when>
      <xsl:when test="self::w:tbl">n</xsl:when>
      <xsl:when test="self::w:customXml">
        <!-- it stays; what it holds decides -->
        <xsl:variable name="inside">
          <xsl:call-template name="ends-with-p"><xsl:with-param name="nodes" select="node()"/><xsl:with-param name="asIs" select="$asIs"/></xsl:call-template>
        </xsl:variable>
        <xsl:choose><xsl:when test="$inside = 'yes'">y</xsl:when><xsl:otherwise>n</xsl:otherwise></xsl:choose>
      </xsl:when>
      <xsl:when test="self::mc:AlternateContent">
        <!-- it stays; every branch must end with a w:p -->
        <xsl:variable name="failing">
          <xsl:for-each select="mc:Choice|mc:Fallback">
            <xsl:variable name="branch">
              <xsl:call-template name="ends-with-p"><xsl:with-param name="nodes" select="node()"/><xsl:with-param name="asIs" select="$asIs"/></xsl:call-template>
            </xsl:variable>
            <xsl:if test="$branch != 'yes'">x</xsl:if>
          </xsl:for-each>
        </xsl:variable>
        <xsl:choose><xsl:when test="string-length($failing) = 0">y</xsl:when><xsl:otherwise>n</xsl:otherwise></xsl:choose>
      </xsl:when>
      <xsl:when test="self::w:sdt">
        <xsl:variable name="action">
          <xsl:choose>
            <xsl:when test="$asIs">copy</xsl:when>
            <xsl:otherwise><xsl:call-template name="sdt-action"/></xsl:otherwise>
          </xsl:choose>
        </xsl:variable>
        <xsl:choose>
          <xsl:when test="$action = 'copy' or $action = 'keep'">
            <!-- the control stays: what its content ends with decides (as it stands, where it is copied) -->
            <xsl:variable name="inside">
              <xsl:call-template name="ends-with-p"><xsl:with-param name="nodes" select="w:sdtContent/node()"/><xsl:with-param name="asIs" select="$action = 'copy'"/></xsl:call-template>
            </xsl:variable>
            <xsl:choose><xsl:when test="$inside = 'yes'">y</xsl:when><xsl:otherwise>n</xsl:otherwise></xsl:choose>
          </xsl:when>
          <xsl:when test="$action = 'unwrap' or $action = 'copy-content'">
            <!-- the control goes and its content stands in its place: its blocks are the cell's -->
            <xsl:variable name="inside">
              <xsl:call-template name="ends-with-p"><xsl:with-param name="nodes" select="w:sdtContent/node()"/><xsl:with-param name="asIs" select="$action = 'copy-content'"/></xsl:call-template>
            </xsl:variable>
            <xsl:choose><xsl:when test="$inside = 'yes'">y</xsl:when><xsl:when test="$inside = 'no'">n</xsl:when><xsl:otherwise>-</xsl:otherwise></xsl:choose>
          </xsl:when>
          <xsl:when test="$action = 'empty'">
            <!-- of what is written for it (a cell, a paragraph for a drawing, an altChunk), the paragraph is the block -->
            <xsl:choose><xsl:when test="./descendant::w:drawing">y</xsl:when><xsl:otherwise>-</xsl:otherwise></xsl:choose>
          </xsl:when>
          <xsl:otherwise>-</xsl:otherwise> <!-- gone: at most a cell is written for it, which is no block -->
        </xsl:choose>
      </xsl:when>
    </xsl:choose>
  </xsl:template>

  <!-- A table may contain zero rows, but a row may not contain zero cells.
       A cell counts wherever it stands in the row: directly, in a cell-level content control or
       custom XML element, or in a branch of a cell-level mc:AlternateContent kept whole
       (CR-051 phase 2); a nested table's cells only ever stand inside a cell of this row.

       The row as converted holds a cell exactly when the row as it stands does: a w:tc is always written as a
       w:tc, and a control which goes with its content leaves a w:tc where it held one.  So the row is asked, and
       then written once as it is converted (it was converted into a variable, counted, and copied out).

       The row's attributes are written with it (its rsids, w14:paraId and w14:textId), as a paragraph's are.
       Until 17.3.8 they were lost: an attribute put into the variable belonged to no element there.  A w:tc
       is written the same way. -->
	<xsl:template match="w:tr">

		<xsl:choose>
			<xsl:when test="not(descendant::w:tc)" /> <!--  remove this row -->
			<xsl:otherwise>
				<xsl:copy>
					<xsl:apply-templates select="@*|node()" />
				</xsl:copy>
			</xsl:otherwise>
		</xsl:choose>

	</xsl:template>

</xsl:stylesheet>
