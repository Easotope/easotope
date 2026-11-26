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

package org.easotope.shared.analysis.tables;

import java.sql.SQLException;

import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.framework.dbcore.tables.TableObjectWithIntegerId;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.dao.DaoManager;
import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.support.ConnectionSource;
import com.j256.ormlite.table.DatabaseTable;

/**
 * A sub-range of a correction interval within which measurements are assumed stable. Per mass
 * spec, the sessions tile the correction intervals: every instant of an interval lies in exactly
 * one session, and no session crosses an interval boundary.
 */
@DatabaseTable(tableName=Session.TABLE_NAME)
public class Session extends TableObjectWithIntegerId {
	private static final long serialVersionUID = 1L;

	public static final String TABLE_NAME = "SESSION_V0";
	public static final String MASSSPECID_FIELD_NAME = "MASSSPECID";
	public static final String VALIDFROM_FIELD_NAME = "VALIDFROM";
	public static final String VALIDUNTIL_FIELD_NAME = "VALIDUNTIL";

	@DatabaseField(columnName=MASSSPECID_FIELD_NAME, canBeNull=false)
	private int massSpecId;
	@DatabaseField(columnName=VALIDFROM_FIELD_NAME, canBeNull=false)
	private long validFrom = DatabaseConstants.EMPTY_DATE;
	@DatabaseField(columnName=VALIDUNTIL_FIELD_NAME, canBeNull=false)
	private long validUntil = DatabaseConstants.EMPTY_DATE;

	public Session() { }

	public Session(int massSpecId, long validFrom, long validUntil) {
		this.massSpecId = massSpecId;
		this.validFrom = validFrom;
		this.validUntil = validUntil;
	}

	public Session(Session session) {
		super(session);

		this.massSpecId = session.massSpecId;
		this.validFrom = session.validFrom;
		this.validUntil = session.validUntil;
	}

	/**
	 * Creates the indexes of this table, if they don't already exist.
	 */
	public static void createIndexes(ConnectionSource connectionSource) throws SQLException {
		Dao<Session,Integer> dao = DaoManager.createDao(connectionSource, Session.class);
		dao.executeRaw("CREATE UNIQUE INDEX IF NOT EXISTS " + TABLE_NAME + "_MASSSPECID_VALIDFROM_IDX ON " + TABLE_NAME + "(" + MASSSPECID_FIELD_NAME + ", " + VALIDFROM_FIELD_NAME + ")");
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

	public long getValidUntil() {
		return validUntil;
	}

	public void setValidUntil(long validUntil) {
		this.validUntil = validUntil;
	}
}
