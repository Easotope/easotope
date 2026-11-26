/*
 * Copyright © 2026 by Devon Bowen.
 *
 * This file is part of Easotope.
 *
 * Easotope is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * Additional permission under GNU GPL version 3 section 7:
 * If you modify this Program, or any covered work, by linking or combining
 * it with the Eclipse Rich Client Platform (or a modified version of that
 * library), containing parts covered by the terms of the Eclipse Public
 * License, the licensors of this Program grant you additional permission
 * to convey the resulting work. Corresponding Source for a non-source form
 * of such a combination shall include the source code for the parts of the
 * Eclipse Rich Client Platform used as well as that of the covered work.
 *
 * Easotope is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Easotope. If not, see <http://www.gnu.org/licenses/>.
 */

package org.easotope.shared.analysis.session;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.TreeSet;

import org.easotope.shared.analysis.tables.CorrIntervalV2;
import org.easotope.shared.analysis.tables.Session;
import org.easotope.shared.rawdata.tables.ReplicateV2;

/**
 * Computes the sessions of a correction interval. Has no database access, so that every caller
 * tiles by the same rules and they can be tested in isolation.
 */
public class SessionTiler {
	/**
	 * Returns the sessions of one correction interval, ordered by start. The first starts at the
	 * interval start and the last ends at the interval end.
	 *
	 * With "sessions from runs", a session also starts wherever the run changes between
	 * consecutive replicates of the interval (ordered by date, then id), at the first instant
	 * past the midpoint between the two. Replicates with equal dates and different runs therefore
	 * both fall into the later session. An empty run is a run like any other. Otherwise, a session
	 * also starts at each candidate start that lies inside the interval after its start.
	 *
	 * @param candidateStarts used only without "sessions from runs"; may contain starts outside the interval
	 * @param replicates used only with "sessions from runs"; may contain replicates outside the interval
	 */
	public static ArrayList<Session> tile(CorrIntervalV2 corrInterval, Collection<Long> candidateStarts, Collection<ReplicateV2> replicates) {
		long intervalStart = corrInterval.getValidFrom();
		long intervalEnd = corrInterval.getValidUntil();

		TreeSet<Long> starts = new TreeSet<Long>();
		starts.add(intervalStart);

		if (corrInterval.isSessionsFromRuns()) {
			ArrayList<ReplicateV2> inInterval = new ArrayList<ReplicateV2>();

			for (ReplicateV2 replicate : replicates) {
				if (replicate.getDate() >= intervalStart && replicate.getDate() <= intervalEnd) {
					inInterval.add(replicate);
				}
			}

			Collections.sort(inInterval, dateThenIdComparator);

			for (int i=1; i<inInterval.size(); i++) {
				ReplicateV2 previous = inInterval.get(i-1);
				ReplicateV2 current = inInterval.get(i);

				if (!previous.getRun().equals(current.getRun())) {
					starts.add(previous.getDate() + (current.getDate() - previous.getDate() + 1) / 2);
				}
			}

		} else {
			for (long candidateStart : candidateStarts) {
				if (candidateStart > intervalStart && candidateStart <= intervalEnd) {
					starts.add(candidateStart);
				}
			}
		}

		ArrayList<Session> sessions = new ArrayList<Session>();
		Long start = starts.first();

		while (start != null) {
			Long nextStart = starts.higher(start);
			sessions.add(new Session(corrInterval.getMassSpecId(), start, nextStart == null ? intervalEnd : nextStart - 1));
			start = nextStart;
		}

		return sessions;
	}

	private static Comparator<ReplicateV2> dateThenIdComparator = new Comparator<ReplicateV2>() {
		@Override
		public int compare(ReplicateV2 replicate1, ReplicateV2 replicate2) {
			int result = Long.compare(replicate1.getDate(), replicate2.getDate());
			return result != 0 ? result : Integer.compare(replicate1.getId(), replicate2.getId());
		}
	};
}
