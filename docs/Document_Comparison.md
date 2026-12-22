# Comparing documents (docx4j-diffx)

### Document comparison scored on kyralaw-redline-bench

- **docx4j 17.3.9's compare scores 97.03 on kyralaw-redline-bench, and 97.10 with the Word for Mac target**, on
  all 685 test pairs, with no integrity failures. [kyralaw-redline-bench](https://huggingface.co/datasets/kyralaw/kyralaw-redline-bench)
  (Kyra Law, MIT licensed) is 733 pairs of synthetic contracts and other legal documents derived from Harvey LAB,
  each with Word for Mac's Compare of the two versions as the reference. A redline is scored on the words it marks
  inserted and deleted, against Word's, and on whether it is still a usable Word document. Accepting every change
  must give the newer version and rejecting every change the older one: an integrity failure is a pair where either
  does not.

| docx4j 17.3.9 | Score | Text F1 | Fidelity | Integrity failures |
| --- | ---: | ---: | ---: | ---: |
| default (Word for Windows' redline) | 97.03 | 95.71 | 0.997 | 0 |
| `docx4j.diff.target=mac` (Word for Mac's redline) | 97.10 | 95.72 | 0.999 | 0 |

- **The Mac target scores higher because the references are Word for Mac's.** It marks the same words. Where the two
  Words write a redline differently, it follows Word for Mac, and the bench's fidelity check sees that in the mix of
  paragraph styles.
- **For scale,** the benchmark's own published results put kyralaw-redline at 97.53, Docxodus 17.0.0 at 96.33 and
  python-redlines 0.3.0 at 94.31 on the same 685 pairs.
- **How it was run:** `Differencer` with moves on (`docx4j.diff.compareMoves=true`, as docx4j-samples-resources'
  `docx4j.properties` sets it) and the composed parts added (`Differencer.addComposedParts`), one pair at a time, on
  Linux with Java 21. The redlines were scored by the benchmark's own scorer, `eval/bench.py --redlines` in
  kyralaw-redline (commit `797ae98`), at dataset revision `15e05ec`.

### The command-line compare

From docx4j 17.3.10, `org.docx4j.diff.Compare` compares two documents from the command line. It is in docx4j-diffx
and in the `docx4j-bundle` jar on Maven Central, which holds everything it needs:

```
java -cp docx4j-bundle-17.3.10.jar org.docx4j.diff.Compare older.docx newer.docx redline.docx
```

The redline is the newer document with its changes from the older tracked, as `Differencer` writes them, with the
composed parts added. The options:

- `--target windows|mac`: whose Compare the redline follows, Word for Windows (the default) or Word for Mac.
- `--moves` or `--no-moves`: moved text is marked as a move, as Word's Compare marks it by default, or as a deletion
  and an insertion.
- `--author NAME` and `--date WHEN` (`now`, or an ISO 8601 date and time): the changes' author (default `docx4j`)
  and date (default a fixed date, so that one pair always gives the same redline).
- `--batch`: compare pairs read from standard input, one per line, the older, newer and output paths separated by
  tabs, in one process. For each pair it writes one line to standard output: `ok`, the output path and the
  milliseconds the comparison took, or `error`, the output path and why, separated by tabs. A pair that fails doesn't
  stop the others.

Without `--target` or `--moves`, `docx4j.properties`' `docx4j.diff.target` and `docx4j.diff.compareMoves` apply. The
exit status is 0 when every redline was written, 1 when a comparison failed and 2 for options it doesn't understand.

### Reproducing the figures

Get docx4j-bundle from Maven Central (it runs on Java 11 or later), the dataset at the revision scored, and
kyralaw-redline, whose scorer runs in its own environment through [uv](https://docs.astral.sh/uv/), at the commit
used:

```sh
curl -O https://repo1.maven.org/maven2/org/docx4j/docx4j-bundle/17.3.10/docx4j-bundle-17.3.10.jar
hf download kyralaw/kyralaw-redline-bench --repo-type dataset \
  --revision 15e05ec5f189476ac8a4ea31e1f99b54ae438e7f --local-dir kyralaw-redline-bench
DATA=$PWD/kyralaw-redline-bench
git clone https://github.com/Kyra-Law/kyralaw-redline && git -C kyralaw-redline checkout 797ae98
```

Then compare the 685 test pairs in one process, and score the redlines:

```sh
OUT=$PWD/redlines
mkdir "$OUT"
for id in $(grep -o '"id": "[^"]*"' "$DATA/test.jsonl" | cut -d'"' -f4); do
  printf '%s\t%s\t%s\n' "$DATA/pairs/$id/old.docx" "$DATA/pairs/$id/new.docx" "$OUT/$id.docx"
done | java -cp docx4j-bundle-17.3.10.jar org.docx4j.diff.Compare --batch
cd kyralaw-redline && uv run python eval/bench.py "$DATA" --redlines docx4j="$OUT"
```

Add `--target mac` after `Compare` for the Mac target. The figures above are 17.3.9's, whose redlines were made with
the same calls from a program of a few lines; the command is new in 17.3.10. The command, run as above, gives the same
figures on every test pair.
