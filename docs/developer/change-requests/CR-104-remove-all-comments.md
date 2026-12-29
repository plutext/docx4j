# CR-104: a public call that removes all comments from a docx, and the CommentsDeleter sample fixed

Status: ACCEPTED 2026-12-29, for 17.3.10. D1 to D6 decided as recommended (Jason: "yes to all", which is also the go to
build and to run phase 2's Word round); D7 decided the same day (§4). D3 changed the same day, from what Word does.
DONE the same day, all three phases: the Getting Started section's wording is Jason's ("good as proposed").

Asked by Jason through the portfolio session, 29 December 2026: "ask docx4j-ce to write a short CR for it, including
fixing the sample".

Owner: Jason Harrop. Drafted with Claude Opus 5.6.

## 0. Summary

People strip comments before they send a document out. docx4j has no public call for it, and its sample,
`CommentsDeleter`, looks like the way to do it but isn't:
- it takes the comment markers out of the body and leaves the comments part, so **every comment's text and author is still
  in the file**;
- it doesn't save the document either.

docx4j already removes a comment properly, inside its tracked-change code. This CR makes that public, for all of a
document's comments, settles what the internal code doesn't cover, and has the sample call it.

## 1. What there is today (measured 29 December 2026, at 6ccfaaa53)

Seven of core-tests' documents with comments, each through the sample's logic and through the internal removal
(`org.docx4j.model.revisions.Removals`, package-private) run for every comment, then saved:

| | Markers left | Comments left in `comments.xml` | Comment parts left |
|---|---|---|---|
| The sample's logic | 0 | all | all |
| The internal removal | 0 | 0 | none; `people.xml` in the three with tracked changes left |

`Removals` takes a comment's markers and reference run from every story, its entry, its entries in `commentsExtended`,
`commentsIds` and `commentsExtensible`, and its replies; with the last comment it drops those parts, and `people.xml`
where no tracked change is left to need it.

What it doesn't cover, by reading the code:
- **Orphan markers**, whose comment has no entry. They aren't found by going through the comments part.
- **Leftover extended parts** in a document with no comments part: dropping stops at the missing part.
- **A glossary document's** own comments part (building blocks).
- **An untyped branch** of an `mc:AlternateContent`: its DOM nodes are skipped.
- **Word's tasks part** (`documenttasks`), which assigns comments to people by name. docx4j has no class for it.

An entry nothing in the text anchors is no problem: going through the comments part finds it.

## 2. The change

- A public method that removes every comment and returns how many. It goes through the comments part's entries, and
  then through any marker still standing in any story.
- The gaps in §1 are closed as §4 decides.
- The sample loads a document, calls the method, saves the result under another name, and says what it removed.
- `CommentFinder` stays: it finds markers, and its javadoc should say that removing them doesn't remove a comment.
- Getting Started has no recipe for removing comments (checked): it gets a short one, beside "Tracked changes".
  `CommentsSample`, which adds a comment, isn't affected.

It isn't an anonymiser: names in tracked changes and document properties stay. The javadoc says so and names
`org.docx4j.anon`.

## 3. Phases

- **Phase 1:** the method, tests and the sample. Tests: replies; a comment inside a tracked insertion, a text box, a
  footnote and a table; orphans both ways; no comments at all; both load modes; and that no comment's text or author
  is anywhere in the saved package. Suites: core-tests. No fidelity gate, as nothing in layout changes.
  - Done 2026-12-29. It is one sweep of every text part, then the comment, tasks and people parts dropped whole, rather
    than §2's walk by comment: orphans and leftover parts need no case of their own. Every part is read before anything
    changes, so one that can't be read stops it with nothing removed.
  - `CommentRemoverTest` (11) on eight built documents, both load modes; core-tests 3,721, 0 failed. 55 real documents,
    427 comments: no comment text or marker left, the body's text unchanged.
- **Phase 2:** a Word round, on Jason's word: Word opens the results silently; and Word's own "Delete All Comments" on the
  same documents, to compare what each leaves (D3, D4).
  - Round `cr104-w1`, 2026-12-29: Word opens docx4j's result for each of seven documents silently, with the text as in
    the source. (The source with orphans is itself repaired by Word; the result isn't.)
  - Seen in Word's saves of the sources: it drops a comment in a text box or a footnote without a word, and an insertion
    holding no text (which is D6). It keeps the tasks part.
  - Round `cr104-w2`, the same day: Word's own `DeleteAllComments` on five of the sources, against a plain save of each.
    It takes away the comments, extended, ids and extensible parts, the tasks part (D4), and the people part where no
    tracked change is left. Where one is, it keeps the part and takes out who only commented (D3). D5 has no comparison:
    Word drops the built glossary on any save. Nor has D6: Word drops an insertion holding no text on any save.
- **Phase 3:** Getting Started, CHANGELOG, and the hand-offs (§5).

About one session's work, and small beside CR-088.

## 4. Decisions (owner: Jason; recommendations)

- **D1. Where it lives.** `CommentRemover.removeAll(WordprocessingMLPackage)` in `org.docx4j.model.revisions`, beside
  `TrackedChanges` and the code it uses. `Comments.removeAll`, the name first suggested, would share its class name with
  `org.docx4j.wml.Comments`. Recommendation: yes.
- **D2. All comments only, in the first version.** No filter by author, or resolved only. A filter invites the mistake this
  CR is about: a caller believing comments are gone. Recommendation: yes.
- **D3. `people.xml`.** Kept while a tracked change is left, as now, though it can then name someone who only commented.
  Recommendation: keep it whole, say so in the javadoc, and check against Word in phase 2.
  - Changed 2026-12-29, after the check (Jason: "CR-104 yes and yes"): it keeps only those the remaining tracked changes
    name, in any story, and goes where there are none, as Word's own Delete All Comments leaves it.
- **D4. The tasks part.** Dropped with the comments, as its tasks refer to them. Recommendation: yes, if phase 2 shows Word
  does the same; until then, drop it, because it names people.
- **D5. The glossary document's comments.** Removed too: "all" should mean the file. Recommendation: yes.
- **D6. An empty `w:ins` or `w:del`** left where a comment's reference was itself a tracked change: removed with it.
  Recommendation: yes.
- **D7. The release: 17.3.10.** Decided by Jason, 29 December 2026, through the portfolio session: "D7 no, it can go in
  17.3.10". (The recommendation was the release after, with a warning in the sample meanwhile; the sample is now fixed
  outright, with no interim warning.) 17.3.10's release verification follows this CR.

## 5. Hand-offs

- docx-platform-tests: the adapter can stop declining `removeAllComments`.
- docx4j-mcp: could offer it as a tool.
- docx4j-python: its version misses an entry nothing anchors (the portfolio's reading; not checked here). core-ts: told.
- The portfolio: the registry entry.
