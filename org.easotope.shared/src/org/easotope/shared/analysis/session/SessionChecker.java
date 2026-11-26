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

import java.sql.SQLException;
import java.util.Collection;
import java.util.List;

import org.easotope.shared.analysis.tables.CorrIntervalV2;
import org.easotope.shared.analysis.tables.Session;

import com.j256.ormlite.support.ConnectionSource;

/**
 * Verifies the stored sessions of a mass spec against its correction intervals. Kept in
 * production code: commands that change sessions call it last, and its exception rolls their
 * transaction back.
 */
public class SessionChecker {
	/**
	 * Throws IllegalStateException unless, per correction interval, the sessions are contiguous,
	 * start at the interval start and end at its end, no session lies outside every interval,
	 * and the given intervals with "sessions from runs" match a fresh tiling from their replicates.
	 *
	 * @param fromRunsIdsToRebuild intervals to compare with a fresh tiling, or null for all with "sessions from runs"
	 */
	public static void check(ConnectionSource connectionSource, int massSpecId, Collection<Integer> fromRunsIdsToRebuild) throws SQLException {
		List<CorrIntervalV2> corrIntervals = SessionMaintenance.loadCorrIntervals(connectionSource, massSpecId);
		List<Session> sessions = SessionMaintenance.loadSessions(connectionSource, massSpecId);
		String prefix = "Session invariant violated for mass spec " + massSpecId + ": ";

		int index = 0;

		for (CorrIntervalV2 corrInterval : corrIntervals) {
			if (index < sessions.size() && sessions.get(index).getValidFrom() < corrInterval.getValidFrom()) {
				throw new IllegalStateException(prefix + "session starting at " + sessions.get(index).getValidFrom() + " lies outside every correction interval.");
			}

			if (index == sessions.size() || sessions.get(index).getValidFrom() != corrInterval.getValidFrom()) {
				throw new IllegalStateException(prefix + "no session starts at the start of correction interval " + corrInterval.getId() + " (" + corrInterval.getValidFrom() + ").");
			}

			int firstIndex = index;
			long expectedStart = corrInterval.getValidFrom();
			long lastEnd = 0;

			while (index < sessions.size() && sessions.get(index).getValidFrom() <= corrInterval.getValidUntil()) {
				Session session = sessions.get(index);

				if (session.getValidFrom() != expectedStart) {
					throw new IllegalStateException(prefix + "session starting at " + session.getValidFrom() + " should start at " + expectedStart + " (gap or overlap).");
				}

				if (session.getValidUntil() < session.getValidFrom() || session.getValidUntil() > corrInterval.getValidUntil()) {
					throw new IllegalStateException(prefix + "session starting at " + session.getValidFrom() + " ends at " + session.getValidUntil() + ", outside correction interval " + corrInterval.getId() + ".");
				}

				lastEnd = session.getValidUntil();
				expectedStart = lastEnd + 1;
				index++;
			}

			if (lastEnd != corrInterval.getValidUntil()) {
				throw new IllegalStateException(prefix + "the last session of correction interval " + corrInterval.getId() + " ends at " + lastEnd + " instead of " + corrInterval.getValidUntil() + ".");
			}

			if (corrInterval.isSessionsFromRuns() && (fromRunsIdsToRebuild == null || fromRunsIdsToRebuild.contains(corrInterval.getId()))) {
				List<Session> stored = sessions.subList(firstIndex, index);
				List<Session> rebuilt = SessionTiler.tile(corrInterval, null, SessionMaintenance.loadReplicates(connectionSource, massSpecId, corrInterval.getValidFrom(), corrInterval.getValidUntil()));
				boolean equal = stored.size() == rebuilt.size();

				for (int i=0; equal && i<stored.size(); i++) {
					equal = stored.get(i).getValidFrom() == rebuilt.get(i).getValidFrom();
				}

				if (!equal) {
					throw new IllegalStateException(prefix + "the sessions of correction interval " + corrInterval.getId() + " don't match its runs.");
				}
			}
		}

		if (index < sessions.size()) {
			throw new IllegalStateException(prefix + "session starting at " + sessions.get(index).getValidFrom() + " lies outside every correction interval.");
		}
	}
}
