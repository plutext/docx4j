/*
 *  Copyright 2009, Plutext Pty Ltd.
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

package org.eclipse.compare;

import java.util.List;

import org.eclipse.compare.rangedifferencer.IRangeComparator;
import org.pageseeder.diffx.token.XMLToken;
import org.pageseeder.diffx.xml.Sequence;

public class EventSequenceComparator implements IRangeComparator {

	List<Sequence> esList;

	/** Each sequence's hash of its tokens' content, computed once */
	private final int[] contentHashes;

	public EventSequenceComparator(List<Sequence> esList) {
		this.esList = esList;
		this.contentHashes = new int[esList.size()];
		for (int i = 0; i < contentHashes.length; i++) {
			int h = 1;
			for (XMLToken token : esList.get(i)) h = 31 * h + token.hashCode();
			contentHashes[i] = h;
		}
	}

	/* (non-Javadoc)
	 * @see org.eclipse.compare.rangedifferencer.IRangeComparator#getRangeCount()
	 */
	public int getRangeCount() {
		return esList.size();
	}

	/* (non-Javadoc)
	 * @see org.eclipse.compare.rangedifferencer.IRangeComparator#rangesEqual(int, org.eclipse.compare.rangedifferencer.IRangeComparator, int)
	 */
	public boolean rangesEqual(int idx, IRangeComparator rc2, int idx2) {
		// Two sequences are equal where their tokens are: pso-diffx's Sequence.hashCode() is its number of tokens,
		// so comparing that alone (as from the move to pso-diffx, 17.0.2, until 17.3.8) took any two paragraphs with
		// as many tokens for the same, whatever their text: a changed paragraph was written as unchanged, and others
		// were aligned with the wrong paragraph.  The content hash first, as the old diffx's canonical hashCode was.
		EventSequenceComparator other = (EventSequenceComparator) rc2;
		return this.contentHashes[idx] == other.contentHashes[idx2]
				&& this.esList.get(idx).equals(other.getItem(idx2));
	}

	/* (non-Javadoc)
	 * @see org.eclipse.compare.rangedifferencer.IRangeComparator#skipRangeComparison(int, int, org.eclipse.compare.rangedifferencer.IRangeComparator)
	 */
	public boolean skipRangeComparison(int length, int maxLength,
			IRangeComparator other) {
		return false;
	}


	public Sequence getItem(int idx) {
		return this.esList.get(idx);
	}


}
