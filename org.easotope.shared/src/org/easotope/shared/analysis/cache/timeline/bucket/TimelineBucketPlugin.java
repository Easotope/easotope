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

package org.easotope.shared.analysis.cache.timeline.bucket;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;

import org.easotope.framework.commands.Command;
import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.framework.dbcore.cmdprocessors.Event;
import org.easotope.framework.dbcore.cmdprocessors.Processor;
import org.easotope.framework.dbcore.cmdprocessors.ProcessorManager;
import org.easotope.shared.analysis.cache.timeline.TimelineBucket;
import org.easotope.shared.analysis.cache.timeline.TimelineBuckets;
import org.easotope.shared.analysis.cache.timeline.TimelineReplicate;
import org.easotope.shared.analysis.events.CorrIntervalsUpdated;
import org.easotope.shared.analysis.events.SessionsUpdated;
import org.easotope.shared.analysis.tables.CorrIntervalV2;
import org.easotope.shared.commands.TimelineGet;
import org.easotope.shared.core.cache.AbstractCache;
import org.easotope.shared.core.cache.CacheHashMap;
import org.easotope.shared.core.cache.CacheKey;
import org.easotope.shared.core.cache.CachePlugin;
import org.easotope.shared.core.cache.logininfo.LoginInfoCache;
import org.easotope.shared.rawdata.events.ReplicateDeleted;
import org.easotope.shared.rawdata.events.ReplicateUpdated;
import org.easotope.shared.rawdata.events.SampleUpdated;
import org.easotope.shared.rawdata.events.ScanDeleted;
import org.easotope.shared.rawdata.events.ScanUpdated;
import org.easotope.shared.rawdata.tables.ReplicateV2;

/**
 * Call parameters: mass spec id, requested bucket indexes, indexes to fetch from the server,
 * initial load, and request id. A cached bucket is stored with its own parameters and the request
 * id NO_REQUEST, so that an event can reload just that bucket.
 */
public class TimelineBucketPlugin extends CachePlugin {
	public static final int NO_REQUEST = -1;

	@Override
	public CacheKey createCacheKey(Object[] parameters) {
		return new TimelineRequestCacheKey((Integer) parameters[4]);
	}

	@Override
	public int getData(AbstractCache abstractCache, Object[] parameters) {
		TimelineGet timelineGet = new TimelineGet();
		timelineGet.setMassSpecId((Integer) parameters[0]);
		timelineGet.setRequestedBuckets((long[]) parameters[2]);
		timelineGet.setInitialLoad((Boolean) parameters[3]);

		Processor processor = ProcessorManager.getInstance().getProcessor();
		processor.process(timelineGet, LoginInfoCache.getInstance().getAuthenticationObjects(), abstractCache);

		return timelineGet.getClientUniqueId();
	}

	@Override
	public void processData(Command command, CacheHashMap cache, Object[] callParameters) {
		TimelineGet timelineGet = (TimelineGet) command;
		int massSpecId = timelineGet.getMassSpecId();

		for (TimelineBucket bucket : timelineGet.getBuckets()) {
			long[] index = new long[] { bucket.getIndex() };
			cache.put(new TimelineBucketCacheKey(massSpecId, bucket.getIndex()), this, new Object[] { massSpecId, index, index, false, NO_REQUEST }, bucket);
		}

		int requestId = (Integer) callParameters[4];

		if (requestId == NO_REQUEST) {
			return;
		}

		long[] deliveredIndexes = (long[]) callParameters[1];

		if (timelineGet.isInitialLoad()) {
			deliveredIndexes = new long[timelineGet.getBuckets().size()];

			for (int i=0; i<deliveredIndexes.length; i++) {
				deliveredIndexes[i] = timelineGet.getBuckets().get(i).getIndex();
			}
		}

		TimelineDelivery delivery = createDelivery(cache, massSpecId, deliveredIndexes, timelineGet.getInitialStartDate(), timelineGet.getInitialEndDate());
		cache.put(new TimelineRequestCacheKey(requestId), this, callParameters, delivery);
	}

	/**
	 * Every requested bucket must already be in the cache.
	 */
	public static TimelineDelivery createDelivery(CacheHashMap cache, int massSpecId, long[] indexes, long initialStartDate, long initialEndDate) {
		ArrayList<TimelineBucket> buckets = new ArrayList<TimelineBucket>();

		for (long index : Arrays.stream(indexes).sorted().distinct().toArray()) {
			buckets.add((TimelineBucket) cache.get(new TimelineBucketCacheKey(massSpecId, index)));
		}

		return new TimelineDelivery(massSpecId, buckets, initialStartDate, initialEndDate);
	}

	@Override
	public void callbackGetCompleted(Object listener, int commandId, Object result) {
		if (listener instanceof TimelineCacheBucketsGetListener) {
			((TimelineCacheBucketsGetListener) listener).timelineBucketsGetCompleted(commandId, (TimelineDelivery) result);
		}
	}

	@Override
	public void callbackGetError(Object listener, int commandId, String message) {
		if (listener instanceof TimelineCacheBucketsGetListener) {
			((TimelineCacheBucketsGetListener) listener).timelineBucketsGetError(commandId, message);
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
	public HashSet<CacheKey> updateCacheBasedOnEvent(Event event, CacheHashMap cache) {
		return null;
	}

	@Override
	public void callbackUpdated(Object listener, int commandId, Object updated) {
		if (listener instanceof TimelineCacheBucketsGetListener) {
			((TimelineCacheBucketsGetListener) listener).timelineBucketUpdated(commandId, (TimelineBucket) updated);
		}
	}

	@Override
	public HashSet<CacheKey> getCacheKeysThatNeedReloadBasedOnEvent(Event event, CacheHashMap cache) {
		HashSet<CacheKey> result = new HashSet<CacheKey>();

		if (event instanceof ReplicateUpdated) {
			ReplicateUpdated replicateUpdated = (ReplicateUpdated) event;
			ReplicateV2 replicate = replicateUpdated.getReplicate();

			addBucketKey(result, cache, replicateUpdated.getOldMassSpecId(), replicateUpdated.getOldDate());
			addBucketKey(result, cache, replicate.getMassSpecId(), replicate.getDate());

		} else if (event instanceof ReplicateDeleted) {
			ReplicateDeleted replicateDeleted = (ReplicateDeleted) event;
			addBucketKey(result, cache, replicateDeleted.getMassSpecId(), replicateDeleted.getDate());

		} else if (event instanceof ScanUpdated) {
			ScanUpdated scanUpdated = (ScanUpdated) event;

			addBucketKey(result, cache, scanUpdated.getOldMassSpecId(), scanUpdated.getOldDate());
			addBucketKey(result, cache, scanUpdated.getMassSpecId(), scanUpdated.getDate());

		} else if (event instanceof ScanDeleted) {
			ScanDeleted scanDeleted = (ScanDeleted) event;
			addBucketKey(result, cache, scanDeleted.getMassSpecId(), scanDeleted.getDate());

		} else if (event instanceof CorrIntervalsUpdated) {
			CorrIntervalsUpdated corrIntervalsUpdated = (CorrIntervalsUpdated) event;

			for (CorrIntervalV2 corrInterval : corrIntervalsUpdated.getCorrIntervals()) {
				long oldValidFrom = corrIntervalsUpdated.getOldValidFrom(corrInterval.getId());
				long oldValidUntil = corrIntervalsUpdated.getOldValidUntil(corrInterval.getId());

				for (CacheKey cacheKey : cache.keySet()) {
					if (!(cacheKey instanceof TimelineBucketCacheKey)) {
						continue;
					}

					TimelineBucketCacheKey bucketCacheKey = (TimelineBucketCacheKey) cacheKey;

					if (bucketCacheKey.getMassSpecId() != corrIntervalsUpdated.getMassSpecId()) {
						continue;
					}

					long start = TimelineBuckets.start(bucketCacheKey.getIndex());
					long end = TimelineBuckets.end(bucketCacheKey.getIndex());

					// must match the overlap test TimelineGet uses to place intervals in buckets
					boolean overlapsNewRange = corrInterval.getValidFrom() < end && corrInterval.getValidUntil() >= start;
					boolean overlapsOldRange = oldValidFrom != DatabaseConstants.EMPTY_DATE && oldValidFrom < end && oldValidUntil >= start;

					if (overlapsNewRange || overlapsOldRange) {
						result.add(cacheKey);
					}
				}
			}

		} else if (event instanceof SessionsUpdated) {
			SessionsUpdated sessionsUpdated = (SessionsUpdated) event;

			for (CacheKey cacheKey : cache.keySet()) {
				if (!(cacheKey instanceof TimelineBucketCacheKey)) {
					continue;
				}

				TimelineBucketCacheKey bucketCacheKey = (TimelineBucketCacheKey) cacheKey;

				if (bucketCacheKey.getMassSpecId() == sessionsUpdated.getMassSpecId() && sessionsUpdated.getFrom() < TimelineBuckets.end(bucketCacheKey.getIndex()) && sessionsUpdated.getUntil() >= TimelineBuckets.start(bucketCacheKey.getIndex())) {
					result.add(cacheKey);
				}
			}

		} else if (event instanceof SampleUpdated) {
			int sampleId = ((SampleUpdated) event).getSample().getId();

			for (CacheKey cacheKey : cache.keySet()) {
				if (!(cacheKey instanceof TimelineBucketCacheKey)) {
					continue;
				}

				for (TimelineReplicate replicate : ((TimelineBucket) cache.get(cacheKey)).getSamples()) {
					if (replicate.getSampleId() == sampleId) {
						result.add(cacheKey);
						break;
					}
				}
			}
		}

		return result;
	}

	private static void addBucketKey(HashSet<CacheKey> result, CacheHashMap cache, int massSpecId, long date) {
		if (date == DatabaseConstants.EMPTY_DATE) {
			return;
		}

		CacheKey cacheKey = cache.getKey(new TimelineBucketCacheKey(massSpecId, TimelineBuckets.index(date)));

		if (cacheKey != null) {
			result.add(cacheKey);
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
