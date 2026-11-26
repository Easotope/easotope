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
 * Splits the session containing validFrom so that a new session starts there. Only allowed in
 * correction intervals without "sessions from runs", whose sessions are set by hand.
 */
public class SessionAdd extends Command {
	private static final long serialVersionUID = 1L;

	private int massSpecId;
	private long validFrom;

	@Override
	public boolean authenticate(ConnectionSource connectionSource, RawFileManager rawFileManager, Hashtable<String,Object> authenticationObjects) throws Exception {
		Permissions permissions = (Permissions) authenticationObjects.get(AuthenticationKeys.PERMISSIONS);
		return permissions.isCanEditCorrIntervals();
	}

	@Override
	public void execute(ConnectionSource connectionSource, RawFileManager rawFileManager, Hashtable<String,Object> authenticationObjects) throws Exception {
		CorrIntervalV2 corrInterval = null;

		for (CorrIntervalV2 thisCorrInterval : SessionMaintenance.loadCorrIntervals(connectionSource, massSpecId)) {
			if (thisCorrInterval.validForTime(validFrom)) {
				corrInterval = thisCorrInterval;
			}
		}

		if (corrInterval == null) {
			setStatus(Command.Status.EXECUTION_ERROR, Messages.sessionAdd_noCorrInterval);
			return;
		}

		if (corrInterval.isSessionsFromRuns()) {
			setStatus(Command.Status.EXECUTION_ERROR, Messages.sessionAdd_sessionsFromRuns);
			return;
		}

		Session containing = null;

		for (Session session : SessionMaintenance.loadSessions(connectionSource, massSpecId)) {
			if (session.getValidFrom() <= validFrom && validFrom <= session.getValidUntil()) {
				containing = session;
			}
		}

		if (containing.getValidFrom() == validFrom) {
			setStatus(Command.Status.EXECUTION_ERROR, Messages.sessionAdd_alreadyExists);
			return;
		}

		Dao<Session,Integer> sessionDao = DaoManager.createDao(connectionSource, Session.class);
		sessionDao.create(new Session(massSpecId, validFrom, containing.getValidUntil()));
		containing.setValidUntil(validFrom - 1);
		sessionDao.update(containing);

		SessionChecker.check(connectionSource, massSpecId, new ArrayList<Integer>());
		addEvent(new SessionsUpdated(massSpecId, containing.getValidFrom(), validFrom));
	}

	public int getMassSpecId() {
		return massSpecId;
	}

	public void setMassSpecId(int massSpecId) {
		this.massSpecId = massSpecId;
	}

	public long getValidFrom() {
		return validFrom;
	}

	public void setValidFrom(long validFrom) {
		this.validFrom = validFrom;
	}
}
