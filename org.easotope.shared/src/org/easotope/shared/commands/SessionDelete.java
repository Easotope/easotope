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

package org.easotope.shared.commands;

import java.util.ArrayList;
import java.util.Hashtable;

import org.easotope.framework.commands.Command;
import org.easotope.framework.dbcore.util.RawFileManager;
import org.easotope.shared.Messages;
import org.easotope.shared.analysis.events.SessionsUpdated;
import org.easotope.shared.analysis.session.SessionChecker;
import org.easotope.shared.analysis.session.SessionMaintenance;
import org.easotope.shared.analysis.tables.CorrIntervalV2;
import org.easotope.shared.analysis.tables.Session;
import org.easotope.shared.core.AuthenticationKeys;
import org.easotope.shared.core.tables.Permissions;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.dao.DaoManager;
import com.j256.ormlite.support.ConnectionSource;

/**
 * Deletes a session; the session before it takes over its range. Only allowed in correction
 * intervals without "sessions from runs", and never for the first session of an interval.
 */
public class SessionDelete extends Command {
	private static final long serialVersionUID = 1L;

	private int sessionId;

	@Override
	public boolean authenticate(ConnectionSource connectionSource, RawFileManager rawFileManager, Hashtable<String,Object> authenticationObjects) throws Exception {
		Permissions permissions = (Permissions) authenticationObjects.get(AuthenticationKeys.PERMISSIONS);
		return permissions.isCanEditCorrIntervals();
	}

	@Override
	public void execute(ConnectionSource connectionSource, RawFileManager rawFileManager, Hashtable<String,Object> authenticationObjects) throws Exception {
		Dao<Session,Integer> sessionDao = DaoManager.createDao(connectionSource, Session.class);
		Session toDelete = sessionDao.queryForId(sessionId);

		if (toDelete == null) {
			setStatus(Command.Status.EXECUTION_ERROR, Messages.sessionDelete_doesNotExist, new Object[] { sessionId });
			return;
		}

		int massSpecId = toDelete.getMassSpecId();
		CorrIntervalV2 corrInterval = null;

		for (CorrIntervalV2 thisCorrInterval : SessionMaintenance.loadCorrIntervals(connectionSource, massSpecId)) {
			if (thisCorrInterval.validForTime(toDelete.getValidFrom())) {
				corrInterval = thisCorrInterval;
			}
		}

		if (corrInterval.isSessionsFromRuns()) {
			setStatus(Command.Status.EXECUTION_ERROR, Messages.sessionDelete_sessionsFromRuns);
			return;
		}

		if (corrInterval.getValidFrom() == toDelete.getValidFrom()) {
			setStatus(Command.Status.EXECUTION_ERROR, Messages.sessionDelete_firstSession);
			return;
		}

		Session previous = null;

		for (Session session : SessionMaintenance.loadSessions(connectionSource, massSpecId)) {
			if (session.getValidFrom() < toDelete.getValidFrom()) {
				previous = session;
			}
		}

		sessionDao.delete(toDelete);
		previous.setValidUntil(toDelete.getValidUntil());
		sessionDao.update(previous);

		SessionChecker.check(connectionSource, massSpecId, new ArrayList<Integer>());
		addEvent(new SessionsUpdated(massSpecId, previous.getValidFrom(), toDelete.getValidFrom()));
	}

	public int getSessionId() {
		return sessionId;
	}

	public void setSessionId(int sessionId) {
		this.sessionId = sessionId;
	}
}
