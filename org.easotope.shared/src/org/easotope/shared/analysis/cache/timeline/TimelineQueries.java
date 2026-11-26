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

package org.easotope.shared.analysis.cache.timeline;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;

import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.framework.dbcore.tables.User;
import org.easotope.shared.analysis.tables.CorrIntervalV2;
import org.easotope.shared.analysis.tables.Session;
import org.easotope.shared.core.AuthenticationKeys;
import org.easotope.shared.core.tables.Permissions;
import org.easotope.shared.rawdata.tables.ReplicateV2;
import org.easotope.shared.rawdata.tables.ScanV3;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.dao.DaoManager;
import com.j256.ormlite.stmt.QueryBuilder;
import com.j256.ormlite.stmt.Where;
import com.j256.ormlite.support.ConnectionSource;

/**
 * Queries shared by TimelineGet and TimelineBoundsGet, so that both apply the same
 * sample-visibility rule.
 */
public class TimelineQueries {
	public enum Source { STANDARDS, SAMPLES, SCANS, CORR_INTERVALS, SESSIONS };

	private int massSpecId;
	private int sampleUserId;

	private Dao<ReplicateV2,Integer> replicateDao;
	private Dao<ScanV3,Integer> scanDao;
	private Dao<CorrIntervalV2,Integer> corrIntervalDao;
	private Dao<Session,Integer> sessionDao;

	public TimelineQueries(ConnectionSource connectionSource, Hashtable<String,Object> authenticationObjects, int massSpecId) throws SQLException {
		Permissions permissions = (Permissions) authenticationObjects.get(AuthenticationKeys.PERMISSIONS);
		User user = (User) authenticationObjects.get(AuthenticationKeys.USER);

		this.massSpecId = massSpecId;
		sampleUserId = permissions.isCanEditAllReplicates() ? DatabaseConstants.EMPTY_DB_ID : user.getId();

		replicateDao = DaoManager.createDao(connectionSource, ReplicateV2.class);
		scanDao = DaoManager.createDao(connectionSource, ScanV3.class);
		corrIntervalDao = DaoManager.createDao(connectionSource, CorrIntervalV2.class);
		sessionDao = DaoManager.createDao(connectionSource, Session.class);
	}

	public Dao<ReplicateV2,Integer> getReplicateDao() {
		return replicateDao;
	}

	public Dao<ScanV3,Integer> getScanDao() {
		return scanDao;
	}

	public Dao<CorrIntervalV2,Integer> getCorrIntervalDao() {
		return corrIntervalDao;
	}

	public List<Long> dates(Source source, boolean ascending, long limit, long minDate) throws SQLException {
		switch (source) {
			case STANDARDS:
			case SAMPLES:
				QueryBuilder<ReplicateV2,Integer> replicateQuery = replicateDao.queryBuilder();
				// standards are found via the index led by SAMPLEID, samples via the one led by MASSSPECID
				String[] fixedColumns = (source == Source.STANDARDS) ? new String[] { ReplicateV2.SAMPLEID_FIELD_NAME, ReplicateV2.MASSSPECID_FIELD_NAME } : new String[] { ReplicateV2.MASSSPECID_FIELD_NAME };
				return queryDates(replicateDao, replicateQuery, replicateWhere(replicateQuery, source), fixedColumns, ReplicateV2.DATE_FIELD_NAME, ascending, limit, minDate);

			case SCANS:
				QueryBuilder<ScanV3,Integer> scanQuery = scanDao.queryBuilder();
				return queryDates(scanDao, scanQuery, scanQuery.where().eq(ScanV3.MASSSPECID_FIELD_NAME, massSpecId), new String[] { ScanV3.MASSSPECID_FIELD_NAME }, ScanV3.DATE_FIELD_NAME, ascending, limit, minDate);

			case CORR_INTERVALS:
				QueryBuilder<CorrIntervalV2,Integer> corrIntervalQuery = corrIntervalDao.queryBuilder();
				return queryDates(corrIntervalDao, corrIntervalQuery, corrIntervalQuery.where().eq(CorrIntervalV2.MASSSPECID_FIELD_NAME, massSpecId), new String[] { CorrIntervalV2.MASSSPECID_FIELD_NAME }, CorrIntervalV2.VALIDFROM_FIELD_NAME, ascending, limit, minDate);

			case SESSIONS:
				QueryBuilder<Session,Integer> sessionQuery = sessionDao.queryBuilder();
				return queryDates(sessionDao, sessionQuery, sessionQuery.where().eq(Session.MASSSPECID_FIELD_NAME, massSpecId), new String[] { Session.MASSSPECID_FIELD_NAME }, Session.VALIDFROM_FIELD_NAME, ascending, limit, minDate);
		}

		return null;
	}

	private static <T> List<Long> queryDates(Dao<T,Integer> dao, QueryBuilder<T,Integer> queryBuilder, Where<T,Integer> where, String[] fixedColumns, String dateColumn, boolean ascending, long limit, long minDate) throws SQLException {
		if (minDate != DatabaseConstants.EMPTY_DATE) {
			where.and();
			where.ge(dateColumn, minDate);
		}

		queryBuilder.selectRaw(dateColumn);
		// fixedColumns are fixed by the where clause, but H2 1.3 only stops at the LIMIT
		// via index order if ORDER BY lists the index's columns from its leading one.
		for (String fixedColumn : fixedColumns) {
			queryBuilder.orderBy(fixedColumn, ascending);
		}

		queryBuilder.orderBy(dateColumn, ascending);
		queryBuilder.limit(limit);

		ArrayList<Long> dates = new ArrayList<Long>();

		for (String[] row : dao.queryRaw(queryBuilder.prepareStatementString()).getResults()) {
			dates.add(Long.parseLong(row[0]));
		}

		return dates;
	}

	public Where<ReplicateV2,Integer> replicateWhere(QueryBuilder<ReplicateV2,Integer> queryBuilder, Source source) throws SQLException {
		Where<ReplicateV2,Integer> where = queryBuilder.where();
		where.eq(ReplicateV2.MASSSPECID_FIELD_NAME, massSpecId);
		where.and();

		if (source == Source.SAMPLES) {
			where.ne(ReplicateV2.SAMPLEID_FIELD_NAME, DatabaseConstants.EMPTY_DB_ID);

			if (sampleUserId != DatabaseConstants.EMPTY_DB_ID) {
				where.and();
				where.eq(ReplicateV2.USERID_FIELD_NAME, sampleUserId);
			}

		} else {
			where.eq(ReplicateV2.SAMPLEID_FIELD_NAME, DatabaseConstants.EMPTY_DB_ID);
		}

		return where;
	}
}
