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


package org.easotope.shared.plugin.analysis.databaseupgradehandler;

import java.sql.SQLException;
import java.util.HashMap;

import org.easotope.framework.core.logging.Log;
import org.easotope.framework.core.logging.Log.Level;
import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.framework.dbcore.tables.TableObjectWithIntegerId;
import org.easotope.framework.dbcore.util.RawFileManager;
import org.easotope.shared.analysis.session.SessionChecker;
import org.easotope.shared.analysis.session.SessionMaintenance;
import org.easotope.shared.analysis.tables.CorrIntervalV2;
import org.easotope.shared.analysis.tables.InitialRepPad;
import org.easotope.shared.analysis.tables.Session;
import org.easotope.shared.analysis.tables.old.CorrIntervalV1;
import org.easotope.shared.core.scratchpad.ReplicatePad;
import org.easotope.shared.core.scratchpad.ScratchPad;
import org.easotope.shared.rawdata.InitialRepPadStore;
import org.easotope.shared.rawdata.InputParameter;
import org.easotope.shared.rawdata.tables.AcquisitionInputV0;
import org.easotope.shared.rawdata.tables.AcquisitionParsedV2;
import org.easotope.shared.rawdata.tables.ReplicateV2;
import org.easotope.shared.rawdata.tables.Sample;
import org.easotope.shared.rawdata.tables.ScanV3;
import org.easotope.shared.rawdata.tables.old.ReplicateV1;

import com.j256.ormlite.dao.CloseableIterator;
import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.dao.DaoManager;
import com.j256.ormlite.support.ConnectionSource;
import com.j256.ormlite.table.TableUtils;

public class Upgrade20231227 extends DatabaseUpgrade {
	@Override
	public int appliesToVersion() {
		return 20231227;
	}

	@Override
	public int resultsInVersion() {
		return 20261125;
	}

	@Override
	public boolean upgrade(RawFileManager rawFileManager, ConnectionSource connectionSource, int originalServerVersion) {
		try {
			addV2Tables(connectionSource);

		} catch (Exception e) {
			Log.getInstance().log(Level.INFO, Upgrade20231227.class, "Error while creating the REPLICATE_V2 and CORRINTERVAL_V2 tables.", e);
			return false;
		}

		try {
			Dao<ReplicateV2,Integer> replicateDao = DaoManager.createDao(connectionSource, ReplicateV2.class);
			// Databases created before the REPLICATE_V0 -> REPLICATE_V1 rename still carry the V0 names.
			replicateDao.executeRaw("DROP INDEX IF EXISTS REPLICATE_V0_SAMPLEID_IDX");
			replicateDao.executeRaw("DROP INDEX IF EXISTS REPLICATE_V1_SAMPLEID_IDX");
			replicateDao.executeRaw("DROP INDEX IF EXISTS REPLICATE_V0_STANDARDID_IDX");
			replicateDao.executeRaw("DROP INDEX IF EXISTS REPLICATE_V1_STANDARDID_IDX");
			ReplicateV2.createIndexes(connectionSource);

			Dao<Sample,Integer> sampleDao = DaoManager.createDao(connectionSource, Sample.class);
			sampleDao.executeRaw("CREATE INDEX IF NOT EXISTS SAMPLE_V0_PROJECTID_IDX ON SAMPLE_V0(PROJECTID)");

			Dao<AcquisitionInputV0,Integer> acquisitionInputDao = DaoManager.createDao(connectionSource, AcquisitionInputV0.class);
			acquisitionInputDao.executeRaw("CREATE INDEX IF NOT EXISTS ACQUISITIONINPUT_V0_ACQUISITIONPARSEDID_IDX ON ACQUISITIONINPUT_V0(ACQUISITIONPARSEDID)");

			ScanV3.createIndexes(connectionSource);

		} catch (SQLException e) {
			Log.getInstance().log(Level.INFO, Upgrade20231227.class, "Error while updating indexes on REPLICATE_V2, SAMPLE_V0, ACQUISITIONINPUT_V0 and SCAN_V3 tables.", e);
			return false;
		}

		try {
			addReplicateRun(connectionSource);

		} catch (Exception e) {
			Log.getInstance().log(Level.INFO, Upgrade20231227.class, "Error while setting REPLICATE_V2.RUN.", e);
			return false;
		}

		try {
			addSessions(connectionSource);

		} catch (Exception e) {
			Log.getInstance().log(Level.INFO, Upgrade20231227.class, "Error while adding sessions.", e);
			return false;
		}

		try {
			addInitialRepPads(connectionSource);

		} catch (Exception e) {
			Log.getInstance().log(Level.INFO, Upgrade20231227.class, "Error while filling the INITIALREPPAD_V0 table.", e);
			return false;
		}

		return true;
	}

	/**
	 * Adds the INITIALREPPAD_V0 table and stores the pad of every replicate. A replicate whose pad can't
	 * be built is left out; its calculations fail as before.
	 */
	private void addInitialRepPads(ConnectionSource connectionSource) throws Exception {
		TableUtils.createTableIfNotExists(connectionSource, InitialRepPad.class);
		// Emptied first so that a rerun after a failed upgrade starts over.
		TableUtils.clearTable(connectionSource, InitialRepPad.class);

		// The reparse that follows the upgrade steps empties the table again.
		if (rebuildAcquisitionsParsed) {
			return;
		}

		Dao<ReplicateV2,Integer> replicateDao = DaoManager.createDao(connectionSource, ReplicateV2.class);
		int stored = 0;
		int failed = 0;

		for (ReplicateV2 replicate : replicateDao.queryForAll()) {
			try {
				InitialRepPadStore.addReplicateToScratchPad(connectionSource, new ScratchPad<ReplicatePad>(), replicate);
				stored++;

			} catch (Exception e) {
				Log.getInstance().log(Level.INFO, Upgrade20231227.class, "Could not build the pad of replicate " + replicate.getId() + ".", e);
				failed++;
			}
		}

		Log.getInstance().log(Level.INFO, Upgrade20231227.class, "Stored the pads of " + stored + " replicates, " + failed + " could not be built.");
	}

	/**
	 * Adds REPLICATE_V1.RUN (empty) and CORRINTERVAL_V1.SESSIONSFROMRUNS (off) and renames the tables to
	 * REPLICATE_V2 and CORRINTERVAL_V2. The earlier upgrade steps read and write these tables through the V1
	 * classes, which must keep matching the columns those steps see.
	 */
	private void addV2Tables(ConnectionSource connectionSource) throws Exception {
		Dao<ReplicateV1,Integer> replicateV1Dao = DaoManager.createDao(connectionSource, ReplicateV1.class);

		// A rerun after a failed upgrade finds the tables already renamed.
		if (replicateV1Dao.isTableExists()) {
			replicateV1Dao.executeRaw("ALTER TABLE " + ReplicateV1.TABLE_NAME + " ADD COLUMN IF NOT EXISTS " + ReplicateV2.RUN_FIELD_NAME + " VARCHAR(" + DatabaseConstants.MAX_STRING_LENGTH + ") DEFAULT '' NOT NULL");
			replicateV1Dao.executeRaw("ALTER TABLE " + ReplicateV1.TABLE_NAME + " RENAME TO " + ReplicateV2.TABLE_NAME);
		}

		Dao<CorrIntervalV1,Integer> corrIntervalV1Dao = DaoManager.createDao(connectionSource, CorrIntervalV1.class);

		if (corrIntervalV1Dao.isTableExists()) {
			corrIntervalV1Dao.executeRaw("ALTER TABLE " + CorrIntervalV1.TABLE_NAME + " ADD COLUMN IF NOT EXISTS " + CorrIntervalV2.SESSIONS_FROM_RUNS_FIELD_NAME + " TINYINT DEFAULT 0 NOT NULL");
			corrIntervalV1Dao.executeRaw("ALTER TABLE " + CorrIntervalV1.TABLE_NAME + " RENAME TO " + CorrIntervalV2.TABLE_NAME);
		}
	}

	/**
	 * Adds the SESSION_V0 table, with one session per correction interval.
	 */
	private void addSessions(ConnectionSource connectionSource) throws Exception {
		TableUtils.createTableIfNotExists(connectionSource, Session.class);
		Session.createIndexes(connectionSource);
		// Emptied first so that a rerun after a failed upgrade starts over.
		TableUtils.clearTable(connectionSource, Session.class);

		for (int massSpecId : SessionMaintenance.loadMassSpecIds(connectionSource)) {
			SessionMaintenance.retileAll(connectionSource, massSpecId, SessionMaintenance.loadCorrIntervals(connectionSource, massSpecId));
			SessionChecker.check(connectionSource, massSpecId, null);
		}
	}

	/**
	 * Sets REPLICATE_V2.RUN, for each replicate, to the run of its earliest
	 * acquisition that has one (ties broken by acquisition input id).
	 */
	private void addReplicateRun(ConnectionSource connectionSource) throws Exception {
		Dao<ReplicateV2,Integer> replicateDao = DaoManager.createDao(connectionSource, ReplicateV2.class);

		Dao<AcquisitionParsedV2,Integer> acquisitionParsedDao = DaoManager.createDao(connectionSource, AcquisitionParsedV2.class);
		HashMap<Integer,AcquisitionRun> parsedIdToRun = new HashMap<Integer,AcquisitionRun>();

		// MEASUREMENTS and BACKGROUND are left out: they are most of the table and aren't needed.
		CloseableIterator<AcquisitionParsedV2> parsedIterator = acquisitionParsedDao.queryBuilder().selectColumns(TableObjectWithIntegerId.ID_FIELD_NAME, AcquisitionParsedV2.DATE_FIELD_NAME, AcquisitionParsedV2.MISC_FIELD_NAME).iterator();

		try {
			while (parsedIterator.hasNext()) {
				AcquisitionParsedV2 acquisitionParsed = parsedIterator.next();
				Object run = acquisitionParsed.getMisc().get(InputParameter.Run);
				String normalizedRun = ReplicateV2.normalizeRun(run instanceof String ? (String) run : null);

				if (!normalizedRun.isEmpty()) {
					parsedIdToRun.put(acquisitionParsed.getId(), new AcquisitionRun(acquisitionParsed.getDate(), DatabaseConstants.EMPTY_DB_ID, normalizedRun));
				}
			}
		} finally {
			parsedIterator.closeQuietly();
		}

		Dao<AcquisitionInputV0,Integer> acquisitionInputDao = DaoManager.createDao(connectionSource, AcquisitionInputV0.class);
		HashMap<Integer,AcquisitionRun> replicateIdToEarliest = new HashMap<Integer,AcquisitionRun>();

		CloseableIterator<AcquisitionInputV0> inputIterator = acquisitionInputDao.queryBuilder().selectColumns(TableObjectWithIntegerId.ID_FIELD_NAME, AcquisitionInputV0.REPLICATEID_FIELD_NAME, AcquisitionInputV0.ACQUISITION_PARSED_ID_FIELD_NAME).iterator();

		try {
			while (inputIterator.hasNext()) {
				AcquisitionInputV0 acquisitionInput = inputIterator.next();
				AcquisitionRun parsedRun = parsedIdToRun.get(acquisitionInput.getAcquisitionParsedId());

				if (parsedRun == null) {
					continue;
				}

				int replicateId = acquisitionInput.getReplicateId();
				AcquisitionRun earliest = replicateIdToEarliest.get(replicateId);

				if (earliest == null || parsedRun.date < earliest.date || (parsedRun.date == earliest.date && acquisitionInput.getId() < earliest.inputId)) {
					replicateIdToEarliest.put(replicateId, new AcquisitionRun(parsedRun.date, acquisitionInput.getId(), parsedRun.run));
				}
			}
		} finally {
			inputIterator.closeQuietly();
		}

		String update = "UPDATE " + ReplicateV2.TABLE_NAME + " SET " + ReplicateV2.RUN_FIELD_NAME + " = ? WHERE " + TableObjectWithIntegerId.ID_FIELD_NAME + " = ?";

		for (Integer replicateId : replicateIdToEarliest.keySet()) {
			replicateDao.updateRaw(update, replicateIdToEarliest.get(replicateId).run, String.valueOf(replicateId));
		}

		Log.getInstance().log(Level.INFO, Upgrade20231227.class, "Set the run of " + replicateIdToEarliest.size() + " replicates.");
	}

	private static class AcquisitionRun {
		final long date;
		final int inputId;
		final String run;

		AcquisitionRun(long date, int inputId, String run) {
			this.date = date;
			this.inputId = inputId;
			this.run = run;
		}
	}
}
