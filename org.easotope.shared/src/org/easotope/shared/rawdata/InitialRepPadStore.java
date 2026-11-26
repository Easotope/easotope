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


package org.easotope.shared.rawdata;

import java.sql.SQLException;
import java.util.List;

import org.easotope.framework.core.logging.Log;
import org.easotope.framework.core.logging.Log.Level;
import org.easotope.shared.analysis.server.GetFromDb;
import org.easotope.shared.analysis.tables.InitialRepPad;
import org.easotope.shared.core.scratchpad.ReplicatePad;
import org.easotope.shared.core.scratchpad.ScratchPad;
import org.easotope.shared.rawdata.tables.ReplicateV2;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.dao.DaoManager;
import com.j256.ormlite.stmt.DeleteBuilder;
import com.j256.ormlite.support.ConnectionSource;
import com.j256.ormlite.table.TableUtils;

/**
 * Replicate pads as RawDataHelper builds them, before any calculation, stored by replicate id so that
 * recalculations don't reload the acquisitions and rebuild the pads. A pad is stored the first time it is
 * built. Every write to a replicate, its acquisition inputs or their parsed acquisitions must call remove()
 * for that replicate.
 */
public class InitialRepPadStore {
	/** Same as RawDataHelper.addReplicateToScratchPad, from the stored pad if there is one. */
	public static int addReplicateToScratchPad(ConnectionSource connectionSource, ScratchPad<ReplicatePad> scratchPad, ReplicateV2 replicate) throws SQLException {
		Dao<InitialRepPad,Integer> initialRepPadDao = DaoManager.createDao(connectionSource, InitialRepPad.class);
		ScratchPad<ReplicatePad> replicateScratchPad = null;

		try {
			InitialRepPad stored = initialRepPadDao.queryBuilder().where().eq(InitialRepPad.REPLICATE_ID_FIELD_NAME, replicate.getId()).queryForFirst();

			if (stored != null) {
				replicateScratchPad = stored.getScratchPad();
			}

		} catch (SQLException e) {
			Log.getInstance().log(Level.INFO, InitialRepPadStore.class, "Error while reading the stored pad of replicate " + replicate.getId() + ".", e);
		}

		if (replicateScratchPad == null) {
			replicateScratchPad = new ScratchPad<ReplicatePad>();
			List<Acquisition> acquisitions = GetFromDb.getAcquisitions(connectionSource, replicate.getId());
			RawDataHelper.addReplicateToScratchPad(replicateScratchPad, replicate, acquisitions);

			try {
				// Removes a row that couldn't be read.
				remove(connectionSource, replicate.getId());
				initialRepPadDao.create(new InitialRepPad(replicate.getId(), replicateScratchPad));

			} catch (SQLException e) {
				Log.getInstance().log(Level.INFO, InitialRepPadStore.class, "Error while storing the pad of replicate " + replicate.getId() + ".", e);
			}
		}

		ReplicatePad replicatePad = replicateScratchPad.getChild(0);
		replicatePad.reassignToParent(scratchPad);
		return scratchPad.getChildren().indexOf(replicatePad);
	}

	public static void remove(ConnectionSource connectionSource, int replicateId) throws SQLException {
		Dao<InitialRepPad,Integer> initialRepPadDao = DaoManager.createDao(connectionSource, InitialRepPad.class);
		DeleteBuilder<InitialRepPad,Integer> deleteBuilder = initialRepPadDao.deleteBuilder();
		deleteBuilder.where().eq(InitialRepPad.REPLICATE_ID_FIELD_NAME, replicateId);
		deleteBuilder.delete();
	}

	public static void removeAll(ConnectionSource connectionSource) throws SQLException {
		if (DaoManager.createDao(connectionSource, InitialRepPad.class).isTableExists()) {
			TableUtils.clearTable(connectionSource, InitialRepPad.class);
		}
	}
}
