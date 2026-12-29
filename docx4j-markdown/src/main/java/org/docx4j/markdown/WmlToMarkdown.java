package org.docx4j.markdown;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.commonmark.ext.footnotes.FootnoteDefinition;
import org.commonmark.ext.footnotes.FootnoteReference;
import org.commonmark.ext.gfm.strikethrough.Strikethrough;
import org.commonmark.ext.gfm.tables.TableBlock;
import org.commonmark.ext.gfm.tables.TableBody;
import org.commonmark.ext.gfm.tables.TableCell;
import org.commonmark.ext.gfm.tables.TableHead;
import org.commonmark.ext.gfm.tables.TableRow;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.BulletList;
import org.commonmark.node.Code;
import org.commonmark.node.Document;
import org.commonmark.node.Emphasis;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Link;
import org.commonmark.node.ListBlock;
import org.commonmark.node.ListItem;
import org.commonmark.node.Node;
import org.commonmark.node.OrderedList;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.Text;
import org.commonmark.node.ThematicBreak;
import org.docx4j.convert.out.common.writer.LinkTargets;
import org.docx4j.model.text.CaseMapping;
import org.docx4j.model.text.ImageDescription;
import org.docx4j.model.text.TextBlock;
import org.docx4j.model.text.TextCell;
import org.docx4j.model.text.TextComment;
import org.docx4j.model.text.TextNumbering;
import org.docx4j.model.text.TextOptions;
import org.docx4j.model.text.TextResult;
import org.docx4j.model.text.TextRevision;
import org.docx4j.model.text.TextRow;
import org.docx4j.model.text.TextRun;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.wml.PPr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes the text model's block model ({@link TextResult}) as a commonmark AST, which
 * MarkdownRenderer then serializes - so markdown escaping is the reference implementation's job,
 * not ours.
 *
 * <p>Since 17.3.4 (CR-046 phase 3) the text is the text model's (WD REQ-202): its view, its
 * stories (the main story, each text box after its anchor, the notes), its hidden text left out,
 * its fields' results, its bound values, charts and equations. This class decides only how a block
 * is written (WD REQ-703): a heading from its outline level, not its style's name; a list from its
 * numbering; bold, italic, struck-through and code text from what a run adds to its paragraph's
 * style (so a Heading's inherent bold doesn't become **markers**); since 17.3.5 (CR-069) raised and
 * lowered text in {@code <sup>} and {@code <sub>}; links from a {@code w:hyperlink}
 * or a HYPERLINK field; images with the describer's text; notes as {@code [^n]}; in the
 * {@code markup} view, CriticMarkup ({@code {++ ++}}, {@code {-- --}}, {@code {>> <<}}).  A table of
 * contents is the text model's to leave out ({@code toc: false}, the default), as it has been
 * Markdown's since 17.2.0.</p>
 */
class WmlToMarkdown {

	private static final Logger log = LoggerFactory.getLogger(WmlToMarkdown.class);

	private static final int TWIPS_PER_LEVEL = 720;

	private final TextResult result;
	private final TextOptions textOptions;
	private final MarkdownExportOptions options;
	/** For a style's own indent (a block quote's depth); may be null. */
	private final WordprocessingMLPackage pkg;

	// open-list state (spans consecutive numbered paragraphs)
	private static final class OpenList {
		final ListBlock node;
		/** The list: its abstractNum where the text model gives one, else its numId. */
		final String numId;
		ListItem lastItem;
		/** The last item's left indent, where its text starts (twips). */
		int itemIndent;
		/** The count the next item must show for this list to go on, else a new list starts at it; null for a bullet list. */
		Integer nextValue;
		OpenList(ListBlock node, String numId) {
			this.node = node;
			this.numId = numId;
		}
	}
	private final Deque<OpenList> openLists = new ArrayDeque<>();
	/** The count each list level last showed ("numId/ilvl"), for a parent item reopened after an interruption. */
	private final java.util.Map<String, Integer> lastValues = new java.util.HashMap<>();

	// open-quote state (spans consecutive Quote paragraphs)
	private BlockQuote openQuote;
	private int openQuoteDepth;

	// >0 while building a GFM table header row (its bold is convention, not markup)
	private int tableHeaderDepth;

	private int imageCounter;
	/** Whether a link target was refused ({@link LinkTargets}): WARN once per document. */
	private boolean linkRefused;

	WmlToMarkdown(TextResult result, WordprocessingMLPackage pkg, MarkdownExportOptions options) {
		this.result = result;
		this.textOptions = result.options();
		this.options = options;
		this.pkg = pkg;
	}

	Document convert() {
		Document document = new Document();
		List<TextBlock> blocks = result.blocks();
		for (int i = 0; i < blocks.size(); i++) {
			TextBlock block = blocks.get(i);
			Node before = document.getLastChild();
			if (isNote(block)) {
				// a note's blocks are its definition, at the place the text model reads it (after the main story)
				closeLists();
				closeQuote();
				int last = i;
				while (last + 1 < blocks.size() && sameNote(block, blocks.get(last + 1))) last++;
				FootnoteDefinition definition = new FootnoteDefinition(
						noteLabel(block.getNoteType(), block.getNoteNumber(), block.getNoteId()));
				body(blocks.subList(i, last + 1), definition);
				closeLists();
				closeQuote();
				trimLeadingMarkerSpace(definition);
				document.appendChild(definition);
				i = last;
			} else {
				i = block(blocks, i, document);
			}
			if (options.isAddressComments()) addressComment(document, before, block);
		}
		closeLists();
		closeQuote();
		return document;
	}

	/**
	 * The block's address before the first top-level node it wrote ({@link MarkdownExportOptions#setAddressComments});
	 * none where it wrote no node of its own: an item or paragraph joining a list or quote already open, an empty
	 * paragraph in a list.
	 */
	private static void addressComment(Document document, Node before, TextBlock block) {
		Node first = before == null ? document.getFirstChild() : before.getNext();
		if (first == null || block.getAddress() == null) return;
		HtmlBlock comment = new HtmlBlock();
		comment.setLiteral("<!-- " + block.getAddress()
				+ (block.getParaId() == null ? "" : " paraId=" + block.getParaId()) + " -->");
		first.insertBefore(comment);
	}

	// ---------------------------------------------------------------- blocks

	private void body(List<TextBlock> blocks, Node container) {
		for (int i = 0; i < blocks.size(); i++) i = block(blocks, i, container);
	}

	/** @return the index of the last block consumed (code blocks span several) */
	private int block(List<TextBlock> blocks, int index, Node container) {
		TextBlock block = blocks.get(index);
		switch (block.getKind()) {
		case TABLE:
			closeLists();
			closeQuote();
			table(block, container);
			return index;
		case CHART:
			closeLists();
			closeQuote();
			chart(block, container);
			return index;
		default:
			return paragraph(blocks, index, container);
		}
	}

	private int paragraph(List<TextBlock> blocks, int index, Node container) {

		TextBlock block = blocks.get(index);
		String style = block.getStyle();

		// thematic break: an empty paragraph carrying a bottom border of its own
		if (block.hasBottomBorder() && isEmpty(block)) {
			closeLists();
			closeQuote();
			ThematicBreak thematicBreak = new ThematicBreak();
			thematicBreak.setLiteral("---"); // else the renderer picks its own idiom
			container.appendChild(thematicBreak);
			return index;
		}

		// display math: a paragraph which IS one m:oMathPara
		TextRun displayMath = soleDisplayMath(block);
		if (displayMath != null) {
			closeLists();
			closeQuote();
			org.docx4j.markdown.math.DisplayMath node = new org.docx4j.markdown.math.DisplayMath();
			node.setLiteral(latex(displayMath));
			container.appendChild(node);
			return index;
		}

		// code block: a code-styled paragraph, or one whose paragraph style's own font is mono;
		// consecutive ones merged into one fence, one line each
		if (isCodeParagraph(block)) {
			closeLists();
			closeQuote();
			StringBuilder literal = new StringBuilder();
			int last = index;
			for (int j = index; j < blocks.size(); j++) {
				TextBlock b = blocks.get(j);
				if (b.getKind() != TextBlock.Kind.PARAGRAPH || !isCodeParagraph(b) || !sameStory(block, b)) break;
				literal.append(codeText(b)).append('\n');
				last = j;
			}
			FencedCodeBlock code = new FencedCodeBlock();
			code.setLiteral(literal.toString());
			container.appendChild(code);
			return last;
		}

		// heading via effective outlineLvl (0..5 -> #..######); checked BEFORE numbering, since
		// built-in Heading styles can carry legacy numPr
		Integer outlineLevel = block.getOutlineLevel();
		if (outlineLevel != null && outlineLevel <= 5) {
			closeLists();
			closeQuote();
			Heading heading = new Heading();
			heading.setLevel(outlineLevel + 1);
			inlines(block, heading, true);
			container.appendChild(heading);
			return index;
		}

		// list paragraph?
		TextNumbering numbering = block.getNumbering();
		if (numbering != null) {
			closeQuote();
			if (numbering.isLabel()) {
				// a level with numFmt none, or a lvlText with no %n, is a label ("NOTE", "EXAMPLE"),
				// not a list: emit it bold at the head of the paragraph
				closeLists();
				String label = numbering.getLevelText() == null ? "" : numbering.getLevelText().trim();
				org.commonmark.node.Paragraph labelled = inlineParagraph(block, false);
				if (label.length() > 0) {
					if (labelled.getFirstChild() != null) {
						labelled.prependChild(new Text(" "));
					}
					StrongEmphasis strong = new StrongEmphasis();
					strong.appendChild(new Text(label));
					labelled.prependChild(strong);
				}
				if (labelled.getFirstChild() != null) {
					container.appendChild(labelled);
				}
				return index;
			}
			listParagraph(block, numbering, container);
			return index;
		}

		// an unlabelled paragraph inside a list (WD REQ-703): Markdown has no empty paragraphs, so an empty
		// one neither ends the list nor joins it; one indented at least to an open item's text (or in the
		// ListParagraph style) is a follow-on paragraph of the deepest such item; any other ends the
		// lists, and the list goes on at its own count where it resumes (listParagraph)
		if (!openLists.isEmpty() && !ImportStyles.QUOTE.equals(style) && !"IntenseQuote".equals(style)) {
			if (isEmpty(block)) return index;
			OpenList into = followOnItem(block, style);
			if (into != null) {
				into.node.setTight(false);
				into.lastItem.appendChild(inlineParagraph(block, true));
				return index;
			}
		}

		closeLists();

		// block quote (nesting depth from the indent beyond the quote style's own)
		if (ImportStyles.QUOTE.equals(style) || "IntenseQuote".equals(style)) {
			int beyond = value(block.getIndentLeft()) - styleIndentLeft(style);
			int depth = 1 + Math.max(0, beyond) / TWIPS_PER_LEVEL;
			appendToQuote(depth, inlineParagraph(block, true), container);
			return index;
		}

		closeQuote();

		org.commonmark.node.Paragraph paragraph = inlineParagraph(block, true);
		if (paragraph.getFirstChild() != null) {
			container.appendChild(paragraph);
		} // markdown has no empty paragraphs; drop them
		return index;
	}

	private org.commonmark.node.Paragraph inlineParagraph(TextBlock block, boolean withListLabel) {
		org.commonmark.node.Paragraph paragraph = new org.commonmark.node.Paragraph();
		inlines(block, paragraph, withListLabel);
		return paragraph;
	}

	private static boolean isEmpty(TextBlock block) {
		for (TextRun r : block.getRuns()) {
			if (r.getKind() == TextRun.Kind.TEXT && !r.getText().isEmpty()) return false;
			if (r.getKind() == TextRun.Kind.IMAGE || r.getKind() == TextRun.Kind.NOTE_REFERENCE) return false;
		}
		return true;
	}

	/** The paragraph's one run, a display equation with no revision; else null. */
	private static TextRun soleDisplayMath(TextBlock block) {
		TextRun found = null;
		for (TextRun r : block.getRuns()) {
			if (r.getKind() == TextRun.Kind.TEXT && r.getText().isEmpty()) continue;
			if (found != null || !r.isDisplayMath() || r.getRevision() != null) return null;
			found = r;
		}
		return found;
	}

	/** An equation's LaTeX: its text without the delimiters. */
	private static String latex(TextRun run) {
		String s = run.getText();
		int d = run.isDisplayMath() ? 2 : 1;
		if (s.length() >= 2 * d) return s.substring(d, s.length() - d);
		return s;
	}

	/** Paragraph styles which are code blocks by name, whatever their font. */
	private static final Set<String> CODE_STYLES = new HashSet<>(Arrays.asList(
			ImportStyles.SOURCE_CODE, "Code", "HTMLPreformatted", "MacroText"));

	/**
	 * A code paragraph: styled as one, or in a named paragraph style whose own font is mono (every
	 * run monospaced, none of them beyond the style).  Inline code is what a run adds to its
	 * paragraph style, so a paragraph whose style is already mono would get no code marks at all;
	 * this is the paragraph-level counterpart.  A mono <em>document default</em> does not count - a
	 * document set in Courier New throughout is prose, not one fence - which is why a named style
	 * is required.
	 *
	 * @since 17.2.0 (CR-005, the export enhancements of 2026-09-18)
	 */
	private static boolean isCodeParagraph(TextBlock block) {
		String style = block.getStyle();
		if (style == null) {
			return false;
		}
		if (CODE_STYLES.contains(style)) {
			return true;
		}
		if (!block.isMonospace()) {
			return false;
		}
		for (TextRun r : block.getRuns()) {
			if (r.getKind() == TextRun.Kind.TEXT && r.isMonospace()) return false;
		}
		return true;
	}

	private static boolean sameStory(TextBlock a, TextBlock b) {
		return a.getStory() == b.getStory() && Objects.equals(a.getNoteId(), b.getNoteId());
	}

	/** A code paragraph's text, unescaped; in {@code markup}, its revisions marked. */
	private String codeText(TextBlock block) {
		StringBuilder sb = new StringBuilder();
		List<TextRun> runs = block.getRuns();
		int i = 0;
		while (i < runs.size()) {
			TextRevision revision = runs.get(i).getRevision();
			int j = i;
			while (j < runs.size() && sameMarker(revision, runs.get(j).getRevision())) j++;
			if (revision != null) sb.append(open(revision));
			for (int k = i; k < j; k++) {
				TextRun r = runs.get(k);
				if (r.getKind() == TextRun.Kind.TEXT) sb.append(CaseMapping.written(r, textOptions));
				else if (r.getKind() == TextRun.Kind.FIELD_CODE) sb.append(r.getText());
			}
			if (revision != null) sb.append(close(revision));
			i = j;
		}
		return sb.toString();
	}

	private static int value(Integer i) {
		return i == null ? 0 : i;
	}

	private final Map<String, Integer> styleIndents = new HashMap<>();

	/** A paragraph style's own left indent, in twips: 0 where it has none, or there are no styles to ask. */
	private int styleIndentLeft(String styleId) {
		Integer cached = styleIndents.get(styleId);
		if (cached != null) return cached;
		int left = 0;
		try {
			// asking a package with no styles part for a resolver would add one to it
			if (pkg != null && pkg.getMainDocumentPart() != null
					&& pkg.getMainDocumentPart().getStyleDefinitionsPart(false) != null) {
				PPr pPr = new PPr();
				PPr.PStyle pStyle = new PPr.PStyle();
				pStyle.setVal(styleId);
				pPr.setPStyle(pStyle);
				PPr effective = pkg.getMainDocumentPart().getPropertyResolver().getEffectivePPr(pPr);
				if (effective != null && effective.getInd() != null) {
					java.math.BigInteger l = effective.getInd().getLeft() != null ? effective.getInd().getLeft()
							: effective.getInd().getStart();
					if (l != null) left = l.intValue();
				}
			}
		} catch (Exception e) {
			log.debug("No indent for style {}: {}", styleId, e.getMessage());
		}
		styleIndents.put(styleId, left);
		return left;
	}

	// ---------------------------------------------------------------- quotes

	private void appendToQuote(int depth, org.commonmark.node.Paragraph paragraph, Node container) {
		if (openQuote == null || depth != openQuoteDepth) {
			closeQuote();
			BlockQuote outer = new BlockQuote();
			BlockQuote inner = outer;
			for (int d = 1; d < depth; d++) {
				BlockQuote next = new BlockQuote();
				inner.appendChild(next);
				inner = next;
			}
			container.appendChild(outer);
			openQuote = inner;
			openQuoteDepth = depth;
		}
		openQuote.appendChild(paragraph);
	}

	private void closeQuote() {
		openQuote = null;
		openQuoteDepth = 0;
	}

	// ---------------------------------------------------------------- lists

	/**
	 * The open list whose last item an unlabelled paragraph continues: the deepest whose item's text
	 * the paragraph is indented to (its left indent at least the item's, and not at the margin), or
	 * the deepest open list for a ListParagraph-styled paragraph; the lists deeper than it are closed.
	 * Null where none: the paragraph ends the lists.
	 */
	private OpenList followOnItem(TextBlock block, String style) {
		int indent = value(block.getIndentLeft());
		boolean listParagraph = ImportStyles.LIST_PARAGRAPH.equals(style);
		int deeper = 0;
		for (OpenList open : openLists) { // deepest first
			if (open.lastItem != null && (listParagraph || indent > 0 && indent >= open.itemIndent)) {
				for (int k = 0; k < deeper; k++) openLists.pop();
				return open;
			}
			deeper++;
		}
		return null;
	}

	private void listParagraph(TextBlock block, TextNumbering numbering, Node container) {

		int ilvl = numbering.getLevel();
		// the list: two w:num on one w:abstractNum are one list, counting on from each other
		String numId = numbering.getAbstractNumId() != null ? numbering.getAbstractNumId() : numbering.getNumId();
		Integer value = numbering.getValue();
		boolean bullet = numbering.isBullet() || numbering.getFormat() == null;

		// close any deeper (or same-level-but-different-list) contexts
		while (openLists.size() > ilvl + 1) {
			openLists.pop();
		}
		if (openLists.size() == ilvl + 1 && !openLists.peek().numId.equals(numId) && ilvl == 0) {
			openLists.pop(); // a different top-level list: restart
		}
		if (openLists.size() == ilvl + 1 && (openLists.peek().node instanceof BulletList) != bullet) {
			openLists.pop(); // a level drawn as the other kind (a w:num overriding it): a list of that kind
		}

		boolean tight = !Boolean.FALSE.equals(block.getContextualSpacing());

		// the list's items show consecutive counts from its start; an item whose count is not the
		// next one (the list resumed after a paragraph that ended it, a w:num sharing the count, a
		// start override) begins a new list at its count
		if (openLists.size() == ilvl + 1 && value != null && openLists.peek().nextValue != null
				&& !value.equals(openLists.peek().nextValue)) {
			openLists.pop();
		}

		// open missing levels (a level skipped over takes the paragraph's kind of list); a parent
		// level reopened after an interruption is an empty item showing the parent's last count
		while (openLists.size() < ilvl + 1) {
			int level = openLists.size();
			ListBlock listBlock = createListBlock(numbering, level == ilvl, tight,
					level == ilvl ? value : lastValues.get(numId + "/" + level));
			if (openLists.isEmpty()) {
				appendList(container, listBlock);
			} else {
				OpenList parent = openLists.peek();
				if (parent.lastItem == null) {
					parent.lastItem = new ListItem();
					parent.node.appendChild(parent.lastItem);
				}
				appendList(parent.lastItem, listBlock);
			}
			openLists.push(new OpenList(listBlock, numId));
		}

		OpenList target = openLists.peek();
		if (!tight) {
			target.node.setTight(false);
		}
		ListItem item = new ListItem();
		item.appendChild(inlineParagraph(block, false));
		target.node.appendChild(item);
		target.lastItem = item;
		target.itemIndent = value(block.getIndentLeft());
		if (target.node instanceof OrderedList && value != null) {
			target.nextValue = value + 1;
			lastValues.put(numId + "/" + ilvl, value);
		}
	}

	/**
	 * A list block.  An ordered one starts at the count given (the item's own, or a reopened parent's
	 * last), else - the paragraph's own level at the top - at the level's w:start; Markdown numbers
	 * the items on from there.
	 */
	private ListBlock createListBlock(TextNumbering numbering, boolean own, boolean tight, Integer count) {
		// a level the numbering definitions don't give is a bullet list
		boolean bullet = numbering.isBullet() || numbering.getFormat() == null;
		ListBlock listBlock;
		if (bullet) {
			listBlock = new BulletList();
		} else {
			OrderedList ordered = new OrderedList();
			if (count != null) {
				if (count != 1) ordered.setMarkerStartNumber(count);
			} else if (own && numbering.getLevel() == 0 && numbering.getStart() > 1) {
				ordered.setMarkerStartNumber(numbering.getStart());
			}
			listBlock = ordered;
		}
		listBlock.setTight(tight);
		return listBlock;
	}

	/**
	 * Appends a list.  Markdown runs two adjacent lists of one kind together, numbering the second on
	 * from the first; a list that directly follows another of its kind therefore takes the other
	 * delimiter (1. or 1)) or bullet (- or *), which CommonMark reads as a new list.
	 */
	private static void appendList(Node parent, ListBlock list) {
		Node previous = parent.getLastChild();
		if (list instanceof OrderedList && previous instanceof OrderedList) {
			((OrderedList) list).setMarkerDelimiter(")".equals(((OrderedList) previous).getMarkerDelimiter()) ? "." : ")");
		} else if (list instanceof BulletList && previous instanceof BulletList) {
			((BulletList) list).setMarker("*".equals(((BulletList) previous).getMarker()) ? "-" : "*");
		}
		parent.appendChild(list);
	}

	private void closeLists() {
		openLists.clear();
	}

	// ---------------------------------------------------------------- tables

	/**
	 * GFM pipes: the header row is the table's {@code w:tblHeader} row, else its first (several
	 * {@code w:tblHeader} rows are one header, their cells' texts {@code  / } apart, as plain text's
	 * listed format joins them); block content in cells flattens to inline with &lt;br&gt;, a
	 * nested table's paragraphs included; vMerge/gridSpan degrade (top-left wins, empty cells
	 * elsewhere) - GFM has no spans.
	 *
	 * <p>The table style's formatting is left out on purpose (CR-030 decision 4): a header row the
	 * style makes bold is not written as **bold** (its being the GFM header says as much), and GFM
	 * has no table styling for the rest.</p>
	 */
	private void table(TextBlock table, Node container) {

		TableBlock tableBlock = new TableBlock();
		TableHead head = new TableHead();
		TableBody body = new TableBody();
		tableBlock.appendChild(head);

		List<TextRow> rows = table.getRows();
		int headerRows = 0;
		while (headerRows < rows.size() && rows.get(headerRows).isHeader()) headerRows++;
		if (headerRows == 0 && !rows.isEmpty()) headerRows = 1;

		if (headerRows > 0) {
			head.appendChild(headerRow(rows.subList(0, headerRows)));
		}
		for (int r = headerRows; r < rows.size(); r++) {
			TableRow row = new TableRow();
			for (TextCell cell : rows.get(r).getCells()) {
				row.appendChild(tableCell(cell, false));
				// gridSpan: pad with empty cells so columns stay aligned
				for (int s = 1; s < cell.getGridSpan(); s++) {
					row.appendChild(emptyCell(false));
				}
			}
			body.appendChild(row);
		}
		if (body.getFirstChild() != null) {
			tableBlock.appendChild(body);
		}
		container.appendChild(tableBlock);
	}

	/** The header: one row's cells, or several rows' cells by grid column, {@code  / } apart. */
	private TableRow headerRow(List<TextRow> rows) {
		TableRow row = new TableRow();
		if (rows.size() == 1) {
			for (TextCell cell : rows.get(0).getCells()) {
				row.appendChild(tableCell(cell, true));
				for (int s = 1; s < cell.getGridSpan(); s++) {
					row.appendChild(emptyCell(true));
				}
			}
			return row;
		}
		// each grid column's cells, from the top: a cell is in the column it starts in
		int width = 0;
		for (TextRow r : rows) {
			int w = 0;
			for (TextCell c : r.getCells()) w += Math.max(1, c.getGridSpan());
			width = Math.max(width, w);
		}
		List<List<TextCell>> columns = new ArrayList<>();
		for (int g = 0; g < width; g++) columns.add(new ArrayList<>());
		for (TextRow r : rows) {
			int g = 0;
			for (TextCell c : r.getCells()) {
				if (!c.isMergeContinue()) columns.get(g).add(c);
				g += Math.max(1, c.getGridSpan());
			}
		}
		for (List<TextCell> column : columns) {
			TableCell cell = emptyCell(true);
			// the column's alignment is its topmost header cell's, as with one header row
			TableCell.Alignment alignment = null;
			if (!column.isEmpty()) {
				List<TextBlock> first = paragraphsOf(column.get(0));
				if (!first.isEmpty()) alignment = cellAlignment(first.get(0));
			}
			InlineSink sink = new InlineSink(cell);
			tableHeaderDepth++;
			try {
				boolean first = true;
				for (TextCell c : column) {
					if (isEmpty(c)) continue;
					if (!first) sink.text(" / ", false, false, false);
					first = false;
					cellContent(c, cell, sink);
				}
			} finally {
				tableHeaderDepth--;
			}
			sink.flush();
			cell.setAlignment(alignment);
			row.appendChild(cell);
		}
		return row;
	}

	private static boolean isEmpty(TextCell cell) {
		for (TextBlock b : cell.getBlocks()) {
			if (b.getKind() == TextBlock.Kind.TABLE) {
				for (TextRow r : b.getRows()) for (TextCell c : r.getCells()) if (!isEmpty(c)) return false;
			} else if (b.getKind() == TextBlock.Kind.PARAGRAPH && (!isEmpty(b) || hasListLabel(b))) {
				return false;
			}
		}
		return true;
	}

	private TableCell tableCell(TextCell textCell, boolean header) {

		TableCell cell = emptyCell(header);

		// vMerge continuation: the merge's top cell already holds the content
		if (textCell.isMergeContinue()) {
			return cell;
		}

		InlineSink sink = new InlineSink(cell);
		if (header) {
			tableHeaderDepth++;
		}
		try {
			cellContent(textCell, cell, sink);
		} finally {
			if (header) {
				tableHeaderDepth--;
			}
		}
		sink.flush();
		return cell;
	}

	/**
	 * A cell's paragraphs, a nested table's included, &lt;br&gt; apart (GFM cells are single-line);
	 * its empty paragraphs left out, as plain text leaves them out (Word ends every cell with a
	 * paragraph, so a nested table or a block-level control comes with an empty one after it).
	 *
	 * <p>A cell's alignment is its first paragraph's effective {@code w:jc}, empty or not; GFM aligns
	 * a column, from its header cell's (the renderer's delimiter row), so a body cell's is not seen.</p>
	 */
	private void cellContent(TextCell textCell, TableCell cell, InlineSink sink) {
		boolean first = true;
		List<TextBlock> paragraphs = paragraphsOf(textCell);
		if (cell.getAlignment() == null && !paragraphs.isEmpty()) {
			cell.setAlignment(cellAlignment(paragraphs.get(0)));
		}
		for (TextBlock b : paragraphs) {
			if (isEmpty(b) && !hasListLabel(b)) continue; // a numbered cell with no text of its own shows its number
			if (!first) {
				sink.node(htmlBr());
			}
			first = false;
			listLabel(b, sink); // GFM has no list in a cell
			runs(b, sink);
		}
	}

	private static List<TextBlock> paragraphsOf(TextCell cell) {
		List<TextBlock> out = new ArrayList<>();
		for (TextBlock b : cell.getBlocks()) {
			if (b.getKind() == TextBlock.Kind.TABLE) {
				for (TextRow r : b.getRows()) for (TextCell c : r.getCells()) out.addAll(paragraphsOf(c));
			} else if (b.getKind() == TextBlock.Kind.PARAGRAPH) {
				out.add(b);
			}
		}
		return out;
	}

	private TableCell emptyCell(boolean header) {
		TableCell cell = new TableCell();
		cell.setHeader(header);
		return cell;
	}

	private static HtmlInline htmlBr() {
		return raw("<br>");
	}

	private static HtmlInline raw(String literal) {
		HtmlInline node = new HtmlInline();
		node.setLiteral(literal);
		return node;
	}

	private static TableCell.Alignment cellAlignment(TextBlock block) {
		if (block.getAlignment() == null) {
			return null;
		}
		switch (block.getAlignment()) {
		case "center":
			return TableCell.Alignment.CENTER;
		case "right":
		case "end":
			return TableCell.Alignment.RIGHT;
		default:
			return null; // LEFT is GFM's default
		}
	}

	// ---------------------------------------------------------------- charts

	/**
	 * A chart: its note (CR-047: {@code [chart: clustered column; value axis: Revenue]}), its title
	 * and its data as a table (CR-035 phase 3), after the paragraph it is in, the categories down
	 * and the series across, numbers formatted by their format codes
	 * ({@link org.docx4j.model.chart.ChartDescription}, {@link org.docx4j.model.chart.ChartTable}).
	 */
	private void chart(TextBlock block, Node container) {
		if (block.getChart() != null) {
			org.commonmark.node.Paragraph note = new org.commonmark.node.Paragraph();
			note.appendChild(new Text(block.getChart().getNote()));
			container.appendChild(note);
		}
		if (block.getChartTitle() != null && !block.getChartTitle().isEmpty()) {
			org.commonmark.node.Paragraph title = new org.commonmark.node.Paragraph();
			title.appendChild(new Text(block.getChartTitle()));
			container.appendChild(title);
		}
		if (block.getChartHeader().isEmpty()) return;
		TableBlock table = new TableBlock();
		TableHead head = new TableHead();
		head.appendChild(chartRow(block.getChartHeader(), true, block.getChartHeader()));
		table.appendChild(head);
		if (!block.getChartRows().isEmpty()) {
			TableBody body = new TableBody();
			for (List<String> r : block.getChartRows()) body.appendChild(chartRow(r, false, block.getChartHeader()));
			table.appendChild(body);
		}
		container.appendChild(table);
	}

	private static TableRow chartRow(List<String> cells, boolean header, List<String> headings) {
		TableRow row = new TableRow();
		int labels = 0;
		while (labels < headings.size() && headings.get(labels).isEmpty()) labels++;
		for (int i = 0; i < cells.size(); i++) {
			TableCell cell = new TableCell();
			cell.setHeader(header);
			if (i >= Math.max(labels, 1)) cell.setAlignment(TableCell.Alignment.RIGHT);
			if (!cells.get(i).isEmpty()) cell.appendChild(new Text(cells.get(i)));
			row.appendChild(cell);
		}
		return row;
	}

	// ---------------------------------------------------------------- notes

	private static boolean isNote(TextBlock block) {
		return block.getNoteType() != null
				&& (block.getStory() == TextBlock.Story.FOOTNOTE || block.getStory() == TextBlock.Story.ENDNOTE
						|| block.getStory() == TextBlock.Story.TEXT_BOX);
	}

	private static boolean sameNote(TextBlock a, TextBlock b) {
		return isNote(b) && a.getNoteType().equals(b.getNoteType()) && Objects.equals(a.getNoteId(), b.getNoteId());
	}

	/**
	 * A note's label: a footnote's number ({@code [^1]}), an endnote's prefixed {@code e}
	 * ({@code [^e1]}), since the two are numbered apart (WD REQ-503); a note whose reference
	 * carries a custom mark has no number, so its {@code w:id} labels it ({@code [^f-5]},
	 * {@code [^e-5]}).
	 */
	private static String noteLabel(String type, int number, String id) {
		boolean foot = TextRun.FOOTNOTE.equals(type);
		if (number > 0) return foot ? Integer.toString(number) : "e" + number;
		return (foot ? "f-" : "e-") + id;
	}

	/** Drop the leading space left behind by the note's own mark. */
	private static void trimLeadingMarkerSpace(FootnoteDefinition definition) {
		Node paragraph = definition.getFirstChild();
		if (paragraph instanceof org.commonmark.node.Paragraph
				&& paragraph.getFirstChild() instanceof Text) {
			Text text = (Text) paragraph.getFirstChild();
			if (text.getLiteral() != null && text.getLiteral().startsWith(" ")) {
				text.setLiteral(text.getLiteral().substring(1));
			}
		}
	}

	// ---------------------------------------------------------------- inlines

	/**
	 * Accumulates same-formatted text, wrapping it on flush. Adjacent struck text shares one pair of {@code ~~},
	 * whatever else differs, with the white space at either end outside it, and none round white space alone
	 * (WD REQ-703, REQ-712): {@code ~~ one ~~~~two~~} wouldn't be read as struck.
	 */
	private static final class InlineSink {
		final Node parent;
		final StringBuilder buf = new StringBuilder();
		/** The struck text being written, and white space that belongs in it only if more struck text follows. */
		private Strikethrough struck;
		private String space = "";
		boolean bold;
		boolean italic;
		boolean strike;
		TextRun.VerticalAlignment vertical = TextRun.VerticalAlignment.BASELINE;
		InlineSink(Node parent) {
			this.parent = parent;
		}
		void text(String s, boolean b, boolean i, boolean st) {
			text(s, b, i, st, TextRun.VerticalAlignment.BASELINE);
		}
		void text(String s, boolean b, boolean i, boolean st, TextRun.VerticalAlignment v) {
			if ((b != bold || i != italic || st != strike || v != vertical) && buf.length() > 0) {
				write();
			}
			bold = b;
			italic = i;
			strike = st;
			vertical = v;
			buf.append(s);
		}
		void node(Node n) {
			flush();
			parent.appendChild(n);
		}
		/** Writes what there is, and ends any struck text. */
		void flush() {
			write();
			endStruck();
		}
		/** A code span, in the struck text where it is struck; one of white space alone isn't marked. */
		void code(String s, boolean st, TextRun.VerticalAlignment v) {
			write();
			st = st && !s.chars().allMatch(c -> isSpace((char) c));
			if (!st) endStruck();
			// the tags around the code span, not in it, where they would be its text
			append(st ? struck("") : parent, new Code(s), v);
		}
		private void write() {
			if (buf.length() == 0) {
				return;
			}
			String s = buf.toString();
			buf.setLength(0);
			if (!strike) {
				endStruck();
				append(parent, formatted(s), vertical);
				return;
			}
			int from = 0, to = s.length();
			while (from < to && isSpace(s.charAt(from))) from++;
			while (to > from && isSpace(s.charAt(to - 1))) to--;
			if (from == to) { // white space alone
				if (struck == null) parent.appendChild(new Text(s));
				else space += s;
				return;
			}
			append(struck(s.substring(0, from)), formatted(s.substring(from, to)), vertical);
			space = s.substring(to);
		}
		/** The struck text to add to, begun if need be; the white space goes before it, or in it. */
		private Strikethrough struck(String before) {
			Node to = struck == null ? parent : struck;
			String s = space + before;
			space = "";
			if (!s.isEmpty()) to.appendChild(new Text(s));
			if (struck == null) {
				struck = new Strikethrough("~~");
				parent.appendChild(struck);
			}
			return struck;
		}
		private void endStruck() {
			if (struck != null) tagsOutside(struck);
			struck = null;
			if (!space.isEmpty()) parent.appendChild(new Text(space));
			space = "";
		}
		/**
		 * One raised or lowered text, struck: its tags go outside the {@code ~~}, as they do outside {@code **}
		 * (REQ-710), since after a letter or digit and before a tag the {@code ~~} would not open.
		 */
		private static void tagsOutside(Strikethrough struck) {
			Node open = struck.getFirstChild(), close = struck.getLastChild();
			if (!(open instanceof HtmlInline) || !(close instanceof HtmlInline) || open == close) return;
			for (Node n = open.getNext(); n != close; n = n.getNext()) if (n instanceof HtmlInline) return;
			struck.insertBefore(open);
			struck.insertAfter(close);
		}
		private Node formatted(String s) {
			Node n = new Text(s);
			// strong inside emphasis: the renderer then emits ***both*** rather
			// than switching the inner marker to _underscores_
			if (bold) {
				StrongEmphasis strong = new StrongEmphasis();
				strong.appendChild(n);
				n = strong;
			}
			if (italic) {
				Emphasis em = new Emphasis();
				em.appendChild(n);
				n = em;
			}
			return n;
		}
		private static void append(Node to, Node n, TextRun.VerticalAlignment v) {
			// the tags outside the emphasis: 48,210<sup>**3**</sup>, where a ** after the
			// digit, before the tag, would not open
			String tag = tag(v);
			if (tag != null) to.appendChild(raw("<" + tag + ">"));
			to.appendChild(n);
			if (tag != null) to.appendChild(raw("</" + tag + ">"));
		}
		private static boolean isSpace(char c) {
			return Character.isWhitespace(c) || Character.isSpaceChar(c);
		}
	}

	/**
	 * The inline HTML a raised or lowered run is written in, {@code sup} or {@code sub}, never a Unicode
	 * superscript or subscript character (WD REQ-710; CR-069); null on the baseline. The tags are the
	 * writer's: document text can't form them, the renderer escaping its {@code <}.
	 */
	private static String tag(TextRun.VerticalAlignment vertical) {
		switch (vertical == null ? TextRun.VerticalAlignment.BASELINE : vertical) {
		case SUPERSCRIPT: return "sup";
		case SUBSCRIPT: return "sub";
		default: return null;
		}
	}

	private void inlines(TextBlock block, Node parent, boolean withListLabel) {
		InlineSink sink = new InlineSink(parent);
		// under list_labels: true, the label the numbering model computes leads a paragraph that
		// isn't written as a list item (a numbered heading's "1.2", a table cell's)
		if (withListLabel) listLabel(block, sink);
		runs(block, sink);
		sink.flush();
	}

	private static boolean hasListLabel(TextBlock block) {
		return block.getListLabel() != null && !block.getListLabel().trim().isEmpty();
	}

	/** The paragraph's list label as text, where it isn't written as a list item (REQ-510). */
	private static void listLabel(TextBlock block, InlineSink sink) {
		if (hasListLabel(block)) sink.text(block.getListLabel().replace('\t', ' '), false, false, false);
	}

	/** A block's runs, in {@code markup} each revision's between its CriticMarkup marks (REQ-703, REQ-702). */
	private void runs(TextBlock block, InlineSink sink) {
		List<TextRun> runs = block.getRuns();
		int i = 0;
		while (i < runs.size()) {
			TextRevision revision = runs.get(i).getRevision();
			int j = i;
			while (j < runs.size() && sameMarker(revision, runs.get(j).getRevision())) j++;
			if (revision != null) open(revision, sink);
			linked(runs.subList(i, j), sink);
			if (revision != null) sink.node(raw(close(revision)));
			i = j;
		}
	}

	/** Runs, those with the same link target in one link. */
	private void linked(List<TextRun> runs, InlineSink sink) {
		int i = 0;
		while (i < runs.size()) {
			String target = runs.get(i).getLink();
			int j = i;
			while (j < runs.size() && Objects.equals(target, runs.get(j).getLink())) j++;
			if (target != null && !LinkTargets.isSafe(target)) {
				// CR-056: a script-scheme target; the text, with no link
				String message = LinkTargets.refusedMessage(target);
				if (linkRefused) log.debug(message); else log.warn(message);
				linkRefused = true;
				target = null;
			}
			if (target == null) {
				for (int k = i; k < j; k++) run(runs.get(k), sink);
			} else {
				Link link = new Link(target, null);
				InlineSink linkSink = new InlineSink(link);
				for (int k = i; k < j; k++) run(runs.get(k), linkSink);
				linkSink.flush();
				sink.node(link);
			}
			i = j;
		}
	}

	private void run(TextRun run, InlineSink sink) {
		switch (run.getKind()) {
		case TEXT:
			text(run, sink);
			return;
		case FIELD_CODE:
		case LIST_LABEL:
			sink.text(run.getText(), false, false, false);
			return;
		case NOTE_REFERENCE:
			if (textOptions.isNotes() && textOptions.isNoteReferences()) {
				sink.node(new FootnoteReference(noteLabel(run.getNoteType(), run.getNoteNumber(), run.getNoteId())));
			}
			return;
		case COMMENT_REFERENCE: {
			TextComment comment = result.comments().get(run.getCommentId());
			// a reply is written after its parent, never at its own reference (REQ-504)
			if (comment == null || comment.getParentId() != null && result.comments().containsKey(comment.getParentId())) return;
			comment(comment, sink);
			for (TextComment reply : comment.getReplies()) comment(reply, sink);
			return;
		}
		case IMAGE:
			image(run, sink);
			return;
		case PAGE_MARKER:
			if (textOptions.isPageMarkers()) sink.text("[page " + run.getPageNumber() + "]", false, false, false);
			return;
		default:
			// a note's own mark (its definition's label carries it), an object (no text)
		}
	}

	private void text(TextRun run, InlineSink sink) {
		String value = CaseMapping.written(run, textOptions); // w:caps in capitals, by the run's language (REQ-607)
		if (value.isEmpty()) return;
		if (run.isMath()) {
			String latex = latex(run);
			if (!latex.isEmpty()) sink.node(new org.docx4j.markdown.math.InlineMath(latex, false));
			return;
		}
		boolean bold = run.isBold() && tableHeaderDepth == 0; // header-row bold is convention, not markup
		String[] lines = value.split("\n", -1);
		for (int l = 0; l < lines.length; l++) {
			if (l > 0) sink.node(new HardLineBreak());
			if (lines[l].isEmpty()) continue;
			if (run.isMonospace()) {
				sink.code(lines[l], run.isStruck(), run.getVerticalAlignment());
			} else {
				sink.text(lines[l], bold, run.isItalic(), run.isStruck(), run.getVerticalAlignment());
			}
		}
	}

	private void comment(TextComment comment, InlineSink sink) {
		sink.node(raw("{>>"));
		detail(comment.getAuthor(), comment.getDate(), sink);
		sink.text(CaseMapping.written(comment, textOptions), false, false, false);
		sink.node(raw("<<}"));
	}

	/** Runs under one marker: the same type, and the same author and date where the detail shows them. */
	private boolean sameMarker(TextRevision a, TextRevision b) {
		if (a == null || b == null) return a == b;
		if (a.getType() != b.getType()) return false;
		switch (textOptions.getMarkupDetail()) {
		case AUTHOR: return Objects.equals(a.getAuthor(), b.getAuthor());
		case AUTHOR_DATE: return Objects.equals(a.getAuthor(), b.getAuthor()) && Objects.equals(a.getDate(), b.getDate());
		default: return true;
		}
	}

	/** The marker as one string, for a code block, where nothing is markup. */
	private String open(TextRevision revision) {
		return (revision.getType() == TextRevision.Type.INSERTION ? "{++" : "{--") + detail(revision.getAuthor(), revision.getDate());
	}

	private void open(TextRevision revision, InlineSink sink) {
		sink.node(raw(revision.getType() == TextRevision.Type.INSERTION ? "{++" : "{--"));
		detail(revision.getAuthor(), revision.getDate(), sink);
	}

	/**
	 * The marker's author and date as text, which the renderer escapes as it does any document text
	 * (CR-056): only the braces are raw. Before, the detail went out raw with them, so an author of
	 * {@code <script>…</script>} reached a renderer that allows raw HTML as markup.
	 */
	private void detail(String author, String date, InlineSink sink) {
		String d = detail(author, date);
		if (!d.isEmpty()) sink.text(d, false, false, false);
	}

	private static String close(TextRevision revision) {
		return revision.getType() == TextRevision.Type.INSERTION ? "++}" : "--}";
	}

	private String detail(String author, String date) {
		switch (textOptions.getMarkupDetail()) {
		case AUTHOR:
			return (author == null ? "" : author) + ": ";
		case AUTHOR_DATE: // REQ-702: a mark with no date writes its author alone
			return (author == null ? "" : author) + (date == null ? "" : ", " + date) + ": ";
		default:
			return "";
		}
	}

	// ---------------------------------------------------------------- images

	/**
	 * A picture with the describer's text (REQ-703, REQ-514): its image part's bytes, or an SVG picture's
	 * SVG where it has no PNG copy (issue 699); a picture whose image can't be had keeps its alt text, with
	 * an empty destination.
	 */
	private void image(TextRun run, InlineSink sink) {
		Part part = run.getImage() == null ? null : run.getImage().getPart();
		String destination = "";
		try {
			if (part instanceof BinaryPartAbstractImage) {
				destination = imageDestination(((BinaryPartAbstractImage) part).getBytes(), part.getContentType(), part);
			} else if (part instanceof org.docx4j.openpackaging.parts.XmlPart && SVG.equals(part.getContentType())) {
				destination = imageDestination(((org.docx4j.openpackaging.parts.XmlPart) part).getXML()
						.getBytes(java.nio.charset.StandardCharsets.UTF_8), SVG, part);
			} else {
				log.debug("A picture with no image part: its alt text, with no destination");
			}
		} catch (Exception e) {
			log.warn("Could not extract an image: its alt text, with no destination", e);
		}
		ImageDescription description = run.getDescription();
		org.commonmark.node.Image image = new org.commonmark.node.Image(destination, null);
		image.appendChild(new Text(description == null ? "" : description.getText()));
		sink.node(image);
	}

	private static final String SVG = "image/svg+xml";

	/** Data URI by default; a file in imageDirPath (with a relative link) when set. */
	private String imageDestination(byte[] bytes, String contentType, Part imagePart) throws Exception {

		if (options.getImageDirPath() == null) {
			return "data:" + contentType + ";base64,"
					+ java.util.Base64.getEncoder().encodeToString(bytes);
		}

		String ext = extensionFor(contentType, imagePart);
		String fileName = "image" + (++imageCounter) + "." + ext;
		java.io.File dir = new java.io.File(options.getImageDirPath());
		dir.mkdirs();
		try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(dir, fileName))) {
			out.write(bytes);
		}
		return (options.getImageTargetUri() == null || options.getImageTargetUri().isEmpty())
				? fileName
				: options.getImageTargetUri() + "/" + fileName;
	}

	private static String extensionFor(String contentType, Part part) {
		switch (contentType == null ? "" : contentType) {
		case "image/png": return "png";
		case "image/jpeg": return "jpg";
		case "image/gif": return "gif";
		case "image/bmp": return "bmp";
		case "image/tiff": return "tif";
		case "image/svg+xml": return "svg";
		case "image/x-emf": return "emf";
		case "image/x-wmf": return "wmf";
		default:
			String name = part.getPartName().getName();
			int dot = name.lastIndexOf('.');
			return (dot >= 0) ? name.substring(dot + 1) : "bin";
		}
	}
}
