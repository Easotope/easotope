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
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

import org.easotope.framework.dbcore.tables.TableObjectWithIntegerId;
import org.easotope.shared.analysis.events.SessionsUpdated;
import org.easotope.shared.analysis.tables.CorrIntervalV2;
import org.easotope.shared.analysis.tables.Session;
import org.easotope.shared.commands.CorrIntervalUpdate;
import org.easotope.shared.rawdata.tables.ReplicateV2;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.dao.DaoManager;
import com.j256.ormlite.support.ConnectionSource;

/**
 * Keeps the sessions of a mass spec in line with its correction intervals and replicates. Every
 * change ends with SessionChecker, which throws on a violated invariant so that the enclosing
 * transaction rolls back.
 */
public class SessionMaintenance {
	/**
	 * Re-tiles all correction intervals of a mass spec after its intervals changed (created,
	 * moved, flag switched, deleted).
	 *
	 * A current session start carries over as a manual start only if it isn't the start of the
	 * interval that contained it before the change, and that interval still exists with
	 * "sessions from runs" off. It then lands in whichever interval now covers it and is dropped
	 * if that interval has "sessions from runs" on or if no interval covers it.
	 *
	 * @param corrIntervalsBefore the mass spec's correction intervals as they were before the change
	 * @return the event describing the changed sessions, or null if none changed
	 */
	public static SessionsUpdated retileAll(ConnectionSource connectionSource, int massSpecId, List<CorrIntervalV2> corrIntervalsBefore) throws SQLException {
		List<CorrIntervalV2> corrIntervals = loadCorrIntervals(connectionSource, massSpecId);
		List<Session> sessions = loadSessions(connectionSource, massSpecId);
		List<Session> wanted = tileAll(connectionSource, massSpecId, corrIntervalsBefore, corrIntervals, sessions);
		ArrayList<Integer> fromRunsIds = new ArrayList<Integer>();

		for (CorrIntervalV2 corrInterval : corrIntervals) {
			if (corrInterval.isSessionsFromRuns()) {
				fromRunsIds.add(corrInterval.getId());
			}
		}

		SessionsUpdated sessionsUpdated = writeDifference(connectionSource, massSpecId, sessions, wanted);
		SessionChecker.check(connectionSource, massSpecId, fromRunsIds);

		return sessionsUpdated;
	}

	/**
	 * Computes, without writing, the sessions that retileAll would store for the intervals
	 * corrIntervalsAfter, given the intervals and sessions before the change (rules: see retileAll).
	 *
	 * @param corrIntervalsAfter the intervals after the change, ordered by start, with their valid-until dates set
	 */
	private static List<Session> tileAll(ConnectionSource connectionSource, int massSpecId, List<CorrIntervalV2> corrIntervalsBefore, List<CorrIntervalV2> corrIntervalsAfter, List<Session> sessions) throws SQLException {
		HashMap<Integer,CorrIntervalV2> idToCorrInterval = new HashMap<Integer,CorrIntervalV2>();

		for (CorrIntervalV2 corrInterval : corrIntervalsAfter) {
			idToCorrInterval.put(corrInterval.getId(), corrInterval);
		}

		ArrayList<Long> candidateStarts = new ArrayList<Long>();

		for (Session session : sessions) {
			for (CorrIntervalV2 corrIntervalBefore : corrIntervalsBefore) {
				if (corrIntervalBefore.validForTime(session.getValidFrom())) {
					CorrIntervalV2 corrIntervalNow = idToCorrInterval.get(corrIntervalBefore.getId());

					if (session.getValidFrom() != corrIntervalBefore.getValidFrom() && corrIntervalNow != null && !corrIntervalNow.isSessionsFromRuns()) {
						candidateStarts.add(session.getValidFrom());
					}

					break;
				}
			}
		}

		ArrayList<Session> wanted = new ArrayList<Session>();

		for (CorrIntervalV2 corrInterval : corrIntervalsAfter) {
			List<ReplicateV2> replicates = null;

			if (corrInterval.isSessionsFromRuns()) {
				replicates = loadReplicates(connectionSource, massSpecId, corrInterval.getValidFrom(), corrInterval.getValidUntil());
			}

			wanted.addAll(SessionTiler.tile(corrInterval, candidateStarts, replicates));
		}

		return wanted;
	}

	/**
	 * Counts the manual session starts that retileAll would delete if the mass spec's intervals
	 * changed from corrIntervalsBefore to corrIntervalsAfter. A start is manual if it lies in an
	 * interval with "sessions from runs" off and isn't that interval's start; it counts as
	 * deleted only if no session would start there afterwards.
	 *
	 * @param corrIntervalsAfter the intervals after the change, ordered by start, with their valid-until dates set
	 */
	public static int countLostManualStarts(ConnectionSource connectionSource, int massSpecId, List<CorrIntervalV2> corrIntervalsBefore, List<CorrIntervalV2> corrIntervalsAfter) throws SQLException {
		List<Session> sessions = loadSessions(connectionSource, massSpecId);
		HashSet<Long> startsAfter = new HashSet<Long>();

		for (Session session : tileAll(connectionSource, massSpecId, corrIntervalsBefore, corrIntervalsAfter, sessions)) {
			startsAfter.add(session.getValidFrom());
		}

		int lost = 0;

		for (Session session : sessions) {
			for (CorrIntervalV2 corrIntervalBefore : corrIntervalsBefore) {
				if (corrIntervalBefore.validForTime(session.getValidFrom())) {
					if (!corrIntervalBefore.isSessionsFromRuns() && session.getValidFrom() != corrIntervalBefore.getValidFrom() && !startsAfter.contains(session.getValidFrom())) {
						lost++;
					}

					break;
				}
			}
		}

		return lost;
	}

	/**
	 * Rebuilds the intervals with "sessions from runs" that cover any of the given times, after
	 * replicates at those times were created, changed or deleted. Intervals without it don't
	 * depend on replicates.
	 *
	 * @return the event describing the changed sessions, or null if none changed
	 */
	public static SessionsUpdated retileForReplicateTimes(ConnectionSource connectionSource, int massSpecId, Collection<Long> times) throws SQLException {
		ArrayList<Session> existing = new ArrayList<Session>();
		ArrayList<Session> wanted = new ArrayList<Session>();
		ArrayList<Integer> fromRunsIds = new ArrayList<Integer>();
		List<Session> sessions = null;

		for (CorrIntervalV2 corrInterval : loadCorrIntervals(connectionSource, massSpecId)) {
			if (!corrInterval.isSessionsFromRuns()) {
				continue;
			}

			boolean covered = false;

			for (long time : times) {
				covered = covered || corrInterval.validForTime(time);
			}

			if (!covered) {
				continue;
			}

			if (sessions == null) {
				sessions = loadSessions(connectionSource, massSpecId);
			}

			for (Session session : sessions) {
				if (corrInterval.validForTime(session.getValidFrom())) {
					existing.add(session);
				}
			}

			List<ReplicateV2> replicates = loadReplicates(connectionSource, massSpecId, corrInterval.getValidFrom(), corrInterval.getValidUntil());
			wanted.addAll(SessionTiler.tile(corrInterval, null, replicates));
			fromRunsIds.add(corrInterval.getId());
		}

		if (fromRunsIds.isEmpty()) {
			return null;
		}

		SessionsUpdated sessionsUpdated = writeDifference(connectionSource, massSpecId, existing, wanted);
		SessionChecker.check(connectionSource, massSpecId, fromRunsIds);

		return sessionsUpdated;
	}

	/**
	 * Makes the stored sessions in existing equal to wanted, matching them by start, so that
	 * sessions whose start didn't move keep their rows.
	 *
	 * @return the event describing the changed rows, or null if none changed
	 */
	private static SessionsUpdated writeDifference(ConnectionSource connectionSource, int massSpecId, List<Session> existing, List<Session> wanted) throws SQLException {
		Dao<Session,Integer> sessionDao = DaoManager.createDao(connectionSource, Session.class);
		HashMap<Long,Session> startToExisting = new HashMap<Long,Session>();

		for (Session session : existing) {
			startToExisting.put(session.getValidFrom(), session);
		}

		ArrayList<Long> changedStarts = new ArrayList<Long>();

		for (Session session : wanted) {
			Session match = startToExisting.remove(session.getValidFrom());

			if (match == null) {
				sessionDao.create(session);
				changedStarts.add(session.getValidFrom());

			} else if (match.getValidUntil() != session.getValidUntil()) {
				match.setValidUntil(session.getValidUntil());
				sessionDao.update(match);
				changedStarts.add(session.getValidFrom());
			}
		}

		for (Session session : startToExisting.values()) {
			sessionDao.delete(session);
			changedStarts.add(session.getValidFrom());
		}

		if (changedStarts.isEmpty()) {
			return null;
		}

		return new SessionsUpdated(massSpecId, Collections.min(changedStarts), Collections.max(changedStarts));
	}

	/**
	 * Returns the mass spec's correction intervals ordered by start.
	 */
	public static List<CorrIntervalV2> loadCorrIntervals(ConnectionSource connectionSource, int massSpecId) throws SQLException {
		Dao<CorrIntervalV2,Integer> corrIntervalDao = DaoManager.createDao(connectionSource, CorrIntervalV2.class);
		List<CorrIntervalV2> corrIntervals = corrIntervalDao.queryForEq(CorrIntervalV2.MASSSPECID_FIELD_NAME, massSpecId);
		Collections.sort(corrIntervals, CorrIntervalUpdate.corrIntervalComparator);
		return corrIntervals;
	}

	/**
	 * Returns the mass spec's sessions ordered by start.
	 */
	public static List<Session> loadSessions(ConnectionSource connectionSource, int massSpecId) throws SQLException {
		Dao<Session,Integer> sessionDao = DaoManager.createDao(connectionSource, Session.class);
		return sessionDao.queryBuilder().orderBy(Session.VALIDFROM_FIELD_NAME, true).where().eq(Session.MASSSPECID_FIELD_NAME, massSpecId).query();
	}

	/**
	 * Returns the mass spec's replicates in [from, until], with only id, date and run filled in.
	 */
	public static List<ReplicateV2> loadReplicates(ConnectionSource connectionSource, int massSpecId, long from, long until) throws SQLException {
		Dao<ReplicateV2,Integer> replicateDao = DaoManager.createDao(connectionSource, ReplicateV2.class);
		return replicateDao.queryBuilder().selectColumns(TableObjectWithIntegerId.ID_FIELD_NAME, ReplicateV2.DATE_FIELD_NAME, ReplicateV2.RUN_FIELD_NAME).where().eq(ReplicateV2.MASSSPECID_FIELD_NAME, massSpecId).and().between(ReplicateV2.DATE_FIELD_NAME, from, until).query();
	}

	/**
	 * Returns the ids of the mass specs that have correction intervals or sessions.
	 */
	public static HashSet<Integer> loadMassSpecIds(ConnectionSource connectionSource) throws SQLException {
		HashSet<Integer> massSpecIds = new HashSet<Integer>();

		Dao<CorrIntervalV2,Integer> corrIntervalDao = DaoManager.createDao(connectionSource, CorrIntervalV2.class);

		for (String[] row : corrIntervalDao.queryRaw("SELECT DISTINCT " + CorrIntervalV2.MASSSPECID_FIELD_NAME + " FROM " + CorrIntervalV2.TABLE_NAME)) {
			massSpecIds.add(Integer.parseInt(row[0]));
		}

		Dao<Session,Integer> sessionDao = DaoManager.createDao(connectionSource, Session.class);

		for (String[] row : sessionDao.queryRaw("SELECT DISTINCT " + Session.MASSSPECID_FIELD_NAME + " FROM " + Session.TABLE_NAME)) {
			massSpecIds.add(Integer.parseInt(row[0]));
		}

		return massSpecIds;
	}
}
