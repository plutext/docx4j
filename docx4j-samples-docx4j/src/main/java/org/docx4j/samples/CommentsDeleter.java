/*
 *  Copyright 2026, Plutext Pty Ltd.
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

 */
package org.docx4j.samples;

import java.io.File;

import org.docx4j.model.revisions.CommentRemover;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;

/**
 * Removes all the comments from a docx, and saves the result as another file.
 *
 * Until 17.3.10 this sample took only the comment markers out of the document's body, which left every
 * comment's text and author in the file.
 *
 * It is not an anonymiser: the authors of tracked changes, and the document's properties, stay.
 */
public class CommentsDeleter {

	public static void main(String[] args) throws Exception {

		File in = new File(args.length > 0 ? args[0] : System.getProperty("user.dir") + "/CommentsDeleter.docx");
		File out = new File(args.length > 1 ? args[1] : System.getProperty("user.dir") + "/OUT_CommentsDeleter.docx");

		WordprocessingMLPackage wordMLPackage = WordprocessingMLPackage.load(in);

		int removed = CommentRemover.removeAll(wordMLPackage);

		wordMLPackage.save(out);
		System.out.println("Removed " + removed + " comment(s); saved " + out);
	}
}
