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

import java.util.Hashtable;

import org.easotope.framework.commands.Command;
import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.framework.dbcore.util.RawFileManager;
import org.easotope.shared.analysis.cache.timeline.TimelineQueries;
import org.easotope.shared.analysis.cache.timeline.TimelineQueries.Source;

import com.j256.ormlite.support.ConnectionSource;

/**
 * Gets the dates of the first and last time selector items for one mass spec. Correction
 * intervals count by their valid-from date.
 */
public class TimelineBoundsGet extends Command {
	private static final long serialVersionUID = 1L;

	private int massSpecId = DatabaseConstants.EMPTY_DB_ID;

	private long firstDateForMassSpec = DatabaseConstants.EMPTY_DATE;
	private long lastDateForMassSpec = DatabaseConstants.EMPTY_DATE;

	@Override
	public boolean authenticate(ConnectionSource connectionSource, RawFileManager rawFileManager, Hashtable<String,Object> authenticationObjects) throws Exception {
		return true;
	}

	@Override
	public void execute(ConnectionSource connectionSource, RawFileManager rawFileManager, Hashtable<String,Object> authenticationObjects) throws Exception {
		TimelineQueries queries = new TimelineQueries(connectionSource, authenticationObjects, massSpecId);

		for (Source source : Source.values()) {
			for (long date : queries.dates(source, true, 1, DatabaseConstants.EMPTY_DATE)) {
				firstDateForMassSpec = (firstDateForMassSpec == DatabaseConstants.EMPTY_DATE) ? date : Math.min(firstDateForMassSpec, date);
			}

			for (long date : queries.dates(source, false, 1, DatabaseConstants.EMPTY_DATE)) {
				lastDateForMassSpec = Math.max(lastDateForMassSpec, date);
			}
		}
	}

	public int getMassSpecId() {
		return massSpecId;
	}

	public void setMassSpecId(int massSpecId) {
		this.massSpecId = massSpecId;
	}

	public long getFirstDateForMassSpec() {
		return firstDateForMassSpec;
	}

	public long getLastDateForMassSpec() {
		return lastDateForMassSpec;
	}
}
