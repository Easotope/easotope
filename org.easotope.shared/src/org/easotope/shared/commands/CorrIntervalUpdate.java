/*
 * Copyright © 2016-2026 by Devon Bowen.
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
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.Iterator;
import java.util.List;

import org.easotope.framework.commands.Command;
import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.framework.dbcore.util.RawFileManager;
import org.easotope.shared.Messages;
import org.easotope.shared.admin.events.CorrIntervalsNeedRecalcById;
import org.easotope.shared.admin.tables.RefGas;
import org.easotope.shared.analysis.events.CorrIntervalsUpdated;
import org.easotope.shared.analysis.events.SessionsUpdated;
import org.easotope.shared.analysis.session.SessionMaintenance;
import org.easotope.shared.analysis.tables.CorrIntervalV2;
import org.easotope.shared.analysis.tables.RepStepParams;
import org.easotope.shared.core.AuthenticationKeys;
import org.easotope.shared.core.tables.Permissions;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.dao.DaoManager;
import com.j256.ormlite.support.ConnectionSource;

public class CorrIntervalUpdate extends Command {
	private static final long serialVersionUID = 1L;

	private CorrIntervalV2 corrInterval = null;
	private boolean confirmed = false;

	@Override
	public boolean authenticate(ConnectionSource connectionSource, RawFileManager rawFileManager, Hashtable<String, Object> authenticationObjects) throws Exception {
		Permissions permissions = (Permissions) authenticationObjects.get(AuthenticationKeys.PERMISSIONS);
		return permissions.isCanEditCorrIntervals();
	}

	@Override
	public void execute(ConnectionSource connectionSource, RawFileManager rawFileManager, Hashtable<String,Object> authenticationObjects) throws Exception {
		Dao<CorrIntervalV2,Integer> corrIntervalDao = DaoManager.createDao(connectionSource, CorrIntervalV2.class);
		List<CorrIntervalV2> allCorrIntervalsForMassSpec = corrIntervalDao.queryForEq(RefGas.MASSSPECID_FIELD_NAME, corrInterval.getMassSpecId());
		List<CorrIntervalV2> corrIntervalsBefore = allCorrIntervalsForMassSpec;

		// check that this date doesn't already exist

		for (CorrIntervalV2 thisCorrInterval : allCorrIntervalsForMassSpec) {
			if (thisCorrInterval.getValidFrom() == corrInterval.getValidFrom() && thisCorrInterval.getId() != corrInterval.getId()) {
				setStatus(Command.Status.EXECUTION_ERROR, Messages.corrIntervalUpdate_corrIntervalValidFromAlreadyExists);
				return;
			}
		}

		if (!confirmed) {
			List<CorrIntervalV2> corrIntervalsAfter = new ArrayList<CorrIntervalV2>();

			for (CorrIntervalV2 thisCorrInterval : corrIntervalsBefore) {
				if (thisCorrInterval.getId() != corrInterval.getId()) {
					corrIntervalsAfter.add(new CorrIntervalV2(thisCorrInterval));
				}
			}

			corrIntervalsAfter.add(new CorrIntervalV2(corrInterval));
			Collections.sort(corrIntervalsAfter, corrIntervalComparator);

			for (int i=0; i<corrIntervalsAfter.size(); i++) {
				corrIntervalsAfter.get(i).setValidUntil(i + 1 < corrIntervalsAfter.size() ? corrIntervalsAfter.get(i + 1).getValidFrom() - 1 : DatabaseConstants.MAX_DATE);
			}

			int lost = SessionMaintenance.countLostManualStarts(connectionSource, corrInterval.getMassSpecId(), corrIntervalsBefore, corrIntervalsAfter);

			if (lost != 0) {
				setStatus(Command.Status.VERIFY_AND_RESEND, Messages.corrIntervalUpdate_discardsManualSessions, new Object[] { lost });
				return;
			}
		}

		// save corr interval
 
		CorrIntervalV2 oldCorrInterval = null;

		if (corrInterval.getId() == DatabaseConstants.EMPTY_DB_ID) {
			corrIntervalDao.create(corrInterval);

		} else {
			oldCorrInterval = corrIntervalDao.queryForId(corrInterval.getId());

			if (oldCorrInterval == null) {
				setStatus(Command.Status.EXECUTION_ERROR, Messages.corrIntervalUpdate_corrIntervalDoesNotExist, new Object[] { corrInterval.getId() } );
				return;
			}

			corrIntervalDao.update(corrInterval);
		}

		// update the "valid until" date on all other corr intervals and generate events

		CorrIntervalsUpdated corrIntervalsUpdatedEvent = new CorrIntervalsUpdated(corrInterval.getMassSpecId());
		CorrIntervalsNeedRecalcById corrIntervalsNeedRecalcById = new CorrIntervalsNeedRecalcById();
		boolean changedCorrIntervalHasBeenAdded = false;

		allCorrIntervalsForMassSpec = corrIntervalDao.queryForEq(RefGas.MASSSPECID_FIELD_NAME, corrInterval.getMassSpecId());
		Collections.sort(allCorrIntervalsForMassSpec, corrIntervalComparator);

		Iterator<CorrIntervalV2> iter = allCorrIntervalsForMassSpec.iterator();
		CorrIntervalV2 previousCorrInterval = null;
		CorrIntervalV2 thisCorrInterval = null;
		CorrIntervalV2 nextCorrInterval = iter.next();

		CorrIntervalV2 precedingCorrInterval = null;

		while (iter.hasNext()) {
			previousCorrInterval = thisCorrInterval;
			thisCorrInterval = nextCorrInterval;
			nextCorrInterval = iter.next();

			if (thisCorrInterval.getId() == corrInterval.getId()) {
				precedingCorrInterval = previousCorrInterval;
			}

			if (thisCorrInterval.getValidUntil() != nextCorrInterval.getValidFrom() - 1) {
				long validUntilBeforeChange = thisCorrInterval.getValidUntil();
				thisCorrInterval.setValidUntil(nextCorrInterval.getValidFrom() - 1);
				corrIntervalDao.update(thisCorrInterval);

				addToEvent(corrIntervalsUpdatedEvent, thisCorrInterval, validUntilBeforeChange, oldCorrInterval);
				corrIntervalsNeedRecalcById.addCorrIntervalId(thisCorrInterval.getId());

				if (thisCorrInterval.getId() == corrInterval.getId()) {
					changedCorrIntervalHasBeenAdded = true;
					corrInterval = thisCorrInterval;
				}
			}
		}

		previousCorrInterval = thisCorrInterval;
		thisCorrInterval = nextCorrInterval;
		nextCorrInterval = null;

		if (thisCorrInterval.getId() == corrInterval.getId()) {
			precedingCorrInterval = previousCorrInterval;
		}

		if (thisCorrInterval.getValidUntil() != DatabaseConstants.MAX_DATE) {
			long validUntilBeforeChange = thisCorrInterval.getValidUntil();
			thisCorrInterval.setValidUntil(DatabaseConstants.MAX_DATE);
			corrIntervalDao.update(thisCorrInterval);

			addToEvent(corrIntervalsUpdatedEvent, thisCorrInterval, validUntilBeforeChange, oldCorrInterval);
			corrIntervalsNeedRecalcById.addCorrIntervalId(thisCorrInterval.getId());

			if (thisCorrInterval.getId() == corrInterval.getId()) {
				changedCorrIntervalHasBeenAdded = true;
				corrInterval = thisCorrInterval;
			}
		}

		if (!changedCorrIntervalHasBeenAdded) {
			addToEvent(corrIntervalsUpdatedEvent, corrInterval, corrInterval.getValidUntil(), oldCorrInterval);
			corrIntervalsNeedRecalcById.addCorrIntervalId(corrInterval.getId());
		}

		addEvent(corrIntervalsUpdatedEvent);
		addEvent(corrIntervalsNeedRecalcById);

		// remove any unnecessary step parameters

		Dao<RepStepParams,Integer> repStepParamsDao = DaoManager.createDao(connectionSource, RepStepParams.class);

		if (oldCorrInterval != null) {
			HashSet<Integer> oldIds = new HashSet<Integer>();

			for (int dataAnalysisId : oldCorrInterval.getDataAnalysis()) {
				oldIds.add(dataAnalysisId);
			}

			for (int dataAnalysisId : corrInterval.getDataAnalysis()) {
				oldIds.remove(dataAnalysisId);
			}

			for (Integer id : oldIds) {
				HashMap<String,Object> fieldValues = new HashMap<String,Object>();
				fieldValues.put(RepStepParams.ANALYSIS_ID_FIELD_NAME, id);
				fieldValues.put(RepStepParams.CORR_INTERVAL_ID_FIELD_NAME, corrInterval.getId());

				repStepParamsDao.delete(repStepParamsDao.queryForFieldValues(fieldValues));
			}
		}

		// add any new step parameters

		HashSet<Integer> newIds = new HashSet<Integer>();

		for (int dataAnalysisId : corrInterval.getDataAnalysis()) {
			newIds.add(dataAnalysisId);
		}

		if (oldCorrInterval != null) {
			for (int dataAnalysisId : oldCorrInterval.getDataAnalysis()) {
				newIds.remove(dataAnalysisId);
			}
		}
		
		for (Integer id : newIds) {
			if (precedingCorrInterval != null && arrayContainsInteger(precedingCorrInterval.getDataAnalysis(), id)) {
				// copy the preceding step parameters

				HashMap<String,Object> fieldValues = new HashMap<String,Object>();
				fieldValues.put(RepStepParams.ANALYSIS_ID_FIELD_NAME, id);
				fieldValues.put(RepStepParams.CORR_INTERVAL_ID_FIELD_NAME, precedingCorrInterval.getId());

				for (RepStepParams oldRepStepParameters : repStepParamsDao.queryForFieldValues(fieldValues)) {
					RepStepParams newRepStepParams = new RepStepParams(oldRepStepParameters);
					newRepStepParams.setId(DatabaseConstants.EMPTY_DB_ID);
					newRepStepParams.setCorrIntervalId(corrInterval.getId());

					repStepParamsDao.create(newRepStepParams);
				}
			}
		}

		SessionsUpdated sessionsUpdated = SessionMaintenance.retileAll(connectionSource, corrInterval.getMassSpecId(), corrIntervalsBefore);

		if (sessionsUpdated != null) {
			addEvent(sessionsUpdated);
		}
	}

	/**
	 * The interval being saved takes its old range from the database row read before the save;
	 * any other interval only had its valid-until date changed.
	 */
	private void addToEvent(CorrIntervalsUpdated corrIntervalsUpdatedEvent, CorrIntervalV2 changedCorrInterval, long validUntilBeforeChange, CorrIntervalV2 oldCorrInterval) {
		if (changedCorrInterval.getId() != corrInterval.getId()) {
			corrIntervalsUpdatedEvent.addCorrInterval(changedCorrInterval, changedCorrInterval.getValidFrom(), validUntilBeforeChange);

		} else if (oldCorrInterval != null) {
			corrIntervalsUpdatedEvent.addCorrInterval(changedCorrInterval, oldCorrInterval.getValidFrom(), oldCorrInterval.getValidUntil());

		} else {
			corrIntervalsUpdatedEvent.addCorrInterval(changedCorrInterval, DatabaseConstants.EMPTY_DATE, DatabaseConstants.EMPTY_DATE);
		}
	}

	private boolean arrayContainsInteger(int[] dataAnalysis, Integer integer) {
		if (dataAnalysis == null) {
			return false;
		}

		for (int i : dataAnalysis) {
			if (i == integer) {
				return true;
			}
		}

		return false;
	}

	public void setCorrInterval(CorrIntervalV2 corrInterval) {
		this.corrInterval = corrInterval;
	}

	public CorrIntervalV2 getCorrInterval() {
		return corrInterval;
	}

	public void setConfirmed(boolean confirmed) {
		this.confirmed = confirmed;
	}

	public static Comparator<CorrIntervalV2> corrIntervalComparator = new Comparator<CorrIntervalV2>() {
		public int compare(CorrIntervalV2 corrInterval1, CorrIntervalV2 corrInterval2) {
			Long startDate1 = corrInterval1.getValidFrom();
			Long startDate2 = corrInterval2.getValidFrom();

			return startDate1.compareTo(startDate2);
		}
	};
}
