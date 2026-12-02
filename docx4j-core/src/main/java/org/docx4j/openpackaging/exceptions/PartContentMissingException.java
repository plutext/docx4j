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
package org.docx4j.openpackaging.exceptions;

/**
 * A part's content was asked for (BinaryPart.getBytes() and the like), and it has none: the package holds a
 * relationship to the part but not the part itself (its source has no such entry: a thumbnail a package names but
 * doesn't hold, say), or the part was never given content.  Unchecked, as getBytes() declares no exception; until
 * 17.3.8 such a part threw a NullPointerException.
 *
 * @since 17.3.8
 */
@SuppressWarnings("serial")
public class PartContentMissingException extends Docx4JRuntimeException implements FlawedPackage {

	public PartContentMissingException(String message) {
		super(message);
	}

}
