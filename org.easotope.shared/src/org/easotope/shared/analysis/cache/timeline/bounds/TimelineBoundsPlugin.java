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

package org.easotope.shared.analysis.cache.timeline.bounds;

import java.util.ArrayList;
import java.util.HashSet;

import org.easotope.framework.commands.Command;
import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.framework.dbcore.cmdprocessors.Event;
import org.easotope.framework.dbcore.cmdprocessors.Processor;
import org.easotope.framework.dbcore.cmdprocessors.ProcessorManager;
import org.easotope.shared.analysis.events.CorrIntervalsUpdated;
import org.easotope.shared.analysis.events.SessionsUpdated;
import org.easotope.shared.analysis.tables.CorrIntervalV2;
import org.easotope.shared.commands.TimelineBoundsGet;
import org.easotope.shared.core.cache.AbstractCache;
import org.easotope.shared.core.cache.CacheHashMap;
import org.easotope.shared.core.cache.CacheKey;
import org.easotope.shared.core.cache.CachePlugin;
import org.easotope.shared.core.cache.logininfo.LoginInfoCache;
import org.easotope.shared.rawdata.events.ReplicateDeleted;
import org.easotope.shared.rawdata.events.ReplicateUpdated;
import org.easotope.shared.rawdata.events.ScanDeleted;
import org.easotope.shared.rawdata.events.ScanUpdated;

/**
 * Events extend the cached bounds in place when an item's new date lies outside them. When an
 * item leaves either end, the new end is only known to the server, so the bounds are reloaded.
 * SessionsUpdated only gives the range of changed starts, so it reloads whenever that range
 * reaches either end.
 */
public class TimelineBoundsPlugin extends CachePlugin {
	@Override
	public CacheKey createCacheKey(Object[] parameters) {
		return new TimelineBoundsCacheKey((Integer) parameters[0]);
	}

	@Override
	public int getData(AbstractCache abstractCache, Object[] parameters) {
		TimelineBoundsGet timelineBoundsGet = new TimelineBoundsGet();
		timelineBoundsGet.setMassSpecId((Integer) parameters[0]);

		Processor processor = ProcessorManager.getInstance().getProcessor();
		processor.process(timelineBoundsGet, LoginInfoCache.getInstance().getAuthenticationObjects(), abstractCache);

		return timelineBoundsGet.getClientUniqueId();
	}

	@Override
	public void processData(Command command, CacheHashMap cache, Object[] callParameters) {
		TimelineBoundsGet timelineBoundsGet = (TimelineBoundsGet) command;
		int massSpecId = timelineBoundsGet.getMassSpecId();

		TimelineBounds bounds = new TimelineBounds(massSpecId, timelineBoundsGet.getFirstDateForMassSpec(), timelineBoundsGet.getLastDateForMassSpec());
		cache.put(new TimelineBoundsCacheKey(massSpecId), this, callParameters, bounds);
	}

	@Override
	public void callbackGetCompleted(Object listener, int commandId, Object result) {
		if (listener instanceof TimelineCacheBoundsGetListener) {
			((TimelineCacheBoundsGetListener) listener).timelineBoundsGetCompleted(commandId, (TimelineBounds) result);
		}
	}

	@Override
	public void callbackGetError(Object listener, int commandId, String message) {
		if (listener instanceof TimelineCacheBoundsGetListener) {
			((TimelineCacheBoundsGetListener) listener).timelineBoundsGetError(commandId, message);
		}
	}

	@Override
	public HashSet<CacheKey> getCacheKeysThatShouldBeDeletedBasedOnEvent(Event event, CacheHashMap cache) {
		return null;
	}

	@Override
	public void callbackDeleted(Object listener, CacheKey cacheKey) {
		assert(false);
	}

	@Override
	public HashSet<CacheKey> getCacheKeysThatNeedReloadBasedOnEvent(Event event, CacheHashMap cache) {
		HashSet<CacheKey> result = new HashSet<CacheKey>();

		for (DateChange dateChange : dateChanges(event)) {
			if (dateChange.oldDate == DatabaseConstants.EMPTY_DATE || (dateChange.newMassSpecId == dateChange.oldMassSpecId && dateChange.newDate == dateChange.oldDate)) {
				continue;
			}

			CacheKey cacheKey = cache.getKey(new TimelineBoundsCacheKey(dateChange.oldMassSpecId));

			if (cacheKey == null) {
				continue;
			}

			TimelineBounds bounds = (TimelineBounds) cache.get(cacheKey);

			if (dateChange.oldDate == bounds.getFirstDateForMassSpec() || dateChange.oldDate == bounds.getLastDateForMassSpec()) {
				result.add(cacheKey);
			}
		}

		if (event instanceof SessionsUpdated) {
			SessionsUpdated sessionsUpdated = (SessionsUpdated) event;
			CacheKey cacheKey = cache.getKey(new TimelineBoundsCacheKey(sessionsUpdated.getMassSpecId()));

			if (cacheKey != null) {
				TimelineBounds bounds = (TimelineBounds) cache.get(cacheKey);

				if (bounds.getFirstDateForMassSpec() == DatabaseConstants.EMPTY_DATE || sessionsUpdated.getFrom() <= bounds.getFirstDateForMassSpec() || sessionsUpdated.getUntil() >= bounds.getLastDateForMassSpec()) {
					result.add(cacheKey);
				}
			}
		}

		return result;
	}

	@Override
	public HashSet<CacheKey> updateCacheBasedOnEvent(Event event, CacheHashMap cache) {
		HashSet<CacheKey> beingReloaded = getCacheKeysThatNeedReloadBasedOnEvent(event, cache);
		HashSet<CacheKey> result = new HashSet<CacheKey>();

		for (DateChange dateChange : dateChanges(event)) {
			if (dateChange.newDate == DatabaseConstants.EMPTY_DATE) {
				continue;
			}

			CacheKey cacheKey = cache.getKey(new TimelineBoundsCacheKey(dateChange.newMassSpecId));

			if (cacheKey == null || beingReloaded.contains(cacheKey)) {
				continue;
			}

			TimelineBounds bounds = (TimelineBounds) cache.get(cacheKey);
			long first = bounds.getFirstDateForMassSpec();
			long last = bounds.getLastDateForMassSpec();

			if (first == DatabaseConstants.EMPTY_DATE) {
				first = dateChange.newDate;
				last = dateChange.newDate;

			} else if (dateChange.newDate < first) {
				first = dateChange.newDate;

			} else if (dateChange.newDate > last) {
				last = dateChange.newDate;

			} else {
				continue;
			}

			result.add(cache.update(cacheKey, new TimelineBounds(dateChange.newMassSpecId, first, last)));
		}

		return result;
	}

	@Override
	public void callbackUpdated(Object listener, int commandId, Object updated) {
		if (listener instanceof TimelineCacheBoundsGetListener) {
			((TimelineCacheBoundsGetListener) listener).timelineBoundsUpdated(commandId, (TimelineBounds) updated);
		}
	}

	/**
	 * A deleted item has no new date; a new item has no old date. Correction intervals count by
	 * their valid-from date.
	 */
	private static ArrayList<DateChange> dateChanges(Event event) {
		ArrayList<DateChange> dateChanges = new ArrayList<DateChange>();

		if (event instanceof ReplicateUpdated) {
			ReplicateUpdated replicateUpdated = (ReplicateUpdated) event;
			dateChanges.add(new DateChange(replicateUpdated.getOldMassSpecId(), replicateUpdated.getOldDate(), replicateUpdated.getReplicate().getMassSpecId(), replicateUpdated.getReplicate().getDate()));

		} else if (event instanceof ReplicateDeleted) {
			ReplicateDeleted replicateDeleted = (ReplicateDeleted) event;
			dateChanges.add(new DateChange(replicateDeleted.getMassSpecId(), replicateDeleted.getDate(), DatabaseConstants.EMPTY_DB_ID, DatabaseConstants.EMPTY_DATE));

		} else if (event instanceof ScanUpdated) {
			ScanUpdated scanUpdated = (ScanUpdated) event;
			dateChanges.add(new DateChange(scanUpdated.getOldMassSpecId(), scanUpdated.getOldDate(), scanUpdated.getMassSpecId(), scanUpdated.getDate()));

		} else if (event instanceof ScanDeleted) {
			ScanDeleted scanDeleted = (ScanDeleted) event;
			dateChanges.add(new DateChange(scanDeleted.getMassSpecId(), scanDeleted.getDate(), DatabaseConstants.EMPTY_DB_ID, DatabaseConstants.EMPTY_DATE));

		} else if (event instanceof CorrIntervalsUpdated) {
			CorrIntervalsUpdated corrIntervalsUpdated = (CorrIntervalsUpdated) event;
			int massSpecId = corrIntervalsUpdated.getMassSpecId();

			for (CorrIntervalV2 corrInterval : corrIntervalsUpdated.getCorrIntervals()) {
				long oldValidFrom = corrIntervalsUpdated.getOldValidFrom(corrInterval.getId());
				int oldMassSpecId = (oldValidFrom == DatabaseConstants.EMPTY_DATE) ? DatabaseConstants.EMPTY_DB_ID : massSpecId;
				dateChanges.add(new DateChange(oldMassSpecId, oldValidFrom, massSpecId, corrInterval.getValidFrom()));
			}
		}

		return dateChanges;
	}

	private static class DateChange {
		private int oldMassSpecId;
		private long oldDate;
		private int newMassSpecId;
		private long newDate;

		private DateChange(int oldMassSpecId, long oldDate, int newMassSpecId, long newDate) {
			this.oldMassSpecId = oldMassSpecId;
			this.oldDate = oldDate;
			this.newMassSpecId = newMassSpecId;
			this.newDate = newDate;
		}
	}

	@Override
	public int saveData(AbstractCache abstractCache, Object[] parameters) {
		assert(false);
		return 0;
	}

	@Override
	public void callbackSaveCompleted(Object listener, Command command) {
		assert(false);
	}

	@Override
	public void callbackSaveError(Object listener, int commandId, String message) {
		assert(false);
	}

	@Override
	public void callbackVerifyAndResend(Object listener, int commandId, String message) {
		assert(false);
	}

	@Override
	public int deleteData(AbstractCache abstractCache, Object[] parameters) {
		assert(false);
		return 0;
	}

	@Override
	public void callbackDeleteCompleted(Object listener, Command command) {
		assert(false);
	}

	@Override
	public void callbackDeleteError(Object listener, int commandId, String message) {
		assert(false);
	}
}
