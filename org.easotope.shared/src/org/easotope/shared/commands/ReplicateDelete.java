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

import java.util.Collections;
import java.util.Hashtable;

import org.easotope.framework.commands.Command;
import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.framework.dbcore.tables.User;
import org.easotope.framework.dbcore.util.RawFileManager;
import org.easotope.shared.admin.events.CorrIntervalsNeedRecalcByTime;
import org.easotope.shared.analysis.events.SessionsUpdated;
import org.easotope.shared.analysis.session.SessionMaintenance;
import org.easotope.shared.core.AuthenticationKeys;
import org.easotope.shared.core.tables.Permissions;
import org.easotope.shared.rawdata.common.DeleteReplicate;
import org.easotope.shared.rawdata.events.ReplicateDeleted;
import org.easotope.shared.rawdata.tables.ReplicateV2;
import org.easotope.shared.rawdata.tables.Sample;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.dao.DaoManager;
import com.j256.ormlite.stmt.QueryBuilder;
import com.j256.ormlite.stmt.Where;
import com.j256.ormlite.support.ConnectionSource;

public class ReplicateDelete extends Command {
	private static final long serialVersionUID = 1L;

	private int replicateId;
	private transient ReplicateV2 replicate;

	@Override
	public boolean authenticate(ConnectionSource connectionSource, RawFileManager rawFileManager, Hashtable<String, Object> authenticationObjects) throws Exception {
		Dao<ReplicateV2,Integer> replicateDao = DaoManager.createDao(connectionSource, ReplicateV2.class);
		replicate = replicateDao.queryForId(replicateId);

		if (replicate == null) {
			return false;
		}

		User user = (User) authenticationObjects.get(AuthenticationKeys.USER);
		Permissions permissions = (Permissions) authenticationObjects.get(AuthenticationKeys.PERMISSIONS);

		return permissions.isCanDeleteAll() || (permissions.isCanDeleteOwn() && user.getId() == replicate.getUserId());
	}

	@Override
	public void execute(ConnectionSource connectionSource, RawFileManager rawFileManager, Hashtable<String, Object> authenticationObjects) throws Exception {
		DeleteReplicate.deleteReplicate(connectionSource, rawFileManager, replicateId);

		CorrIntervalsNeedRecalcByTime corrIntervalsNeedRecalcByTime = new CorrIntervalsNeedRecalcByTime();
		corrIntervalsNeedRecalcByTime.addTime(replicate.getMassSpecId(), replicate.getDate());
		addEvent(corrIntervalsNeedRecalcByTime);

		SessionsUpdated sessionsUpdated = SessionMaintenance.retileForReplicateTimes(connectionSource, replicate.getMassSpecId(), Collections.singletonList(replicate.getDate()));

		if (sessionsUpdated != null) {
			addEvent(sessionsUpdated);
		}

		int sampleId = replicate.getSampleId();
		boolean sampleHasChildren = false;
		int projectId = DatabaseConstants.EMPTY_DB_ID;

		if (sampleId != DatabaseConstants.EMPTY_DB_ID) {
			Dao<Sample,Integer> sampleDao = DaoManager.createDao(connectionSource, Sample.class);
			Sample oldSample = sampleDao.queryForId(sampleId);
			projectId = oldSample.getProjectId();

			Dao<ReplicateV2,Integer> replicateDao = DaoManager.createDao(connectionSource, ReplicateV2.class);
			QueryBuilder<ReplicateV2,Integer> queryBuilder = replicateDao.queryBuilder();
			Where<ReplicateV2,Integer> where = queryBuilder.where();
			where = where.eq(ReplicateV2.SAMPLEID_FIELD_NAME, sampleId);

			sampleHasChildren = replicateDao.queryForFirst(queryBuilder.prepare()) != null;
		}

		addEvent(new ReplicateDeleted(replicateId, replicate.getDate(), replicate.getMassSpecId(), sampleId, sampleHasChildren, projectId));
	}

	public void setReplicateId(int replicateId) {
		this.replicateId = replicateId;
	}
}
