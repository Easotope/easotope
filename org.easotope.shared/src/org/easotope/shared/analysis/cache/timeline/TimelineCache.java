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

import java.util.Arrays;

import org.easotope.framework.commands.Command;
import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.shared.analysis.cache.timeline.bounds.TimelineBoundsPlugin;
import org.easotope.shared.analysis.cache.timeline.bucket.TimelineBucketCacheKey;
import org.easotope.shared.analysis.cache.timeline.bucket.TimelineBucketPlugin;
import org.easotope.shared.analysis.cache.timeline.bucket.TimelineDelivery;
import org.easotope.shared.core.cache.AbstractCache;
import org.easotope.shared.core.cache.CacheListener;

/**
 * Buckets and bounds are kept for the life of the session and reloaded by events.
 */
public class TimelineCache extends AbstractCache {
	private TimelineBucketPlugin bucketPlugin = new TimelineBucketPlugin();
	private TimelineBoundsPlugin boundsPlugin = new TimelineBoundsPlugin();
	private int lastRequestId = 0;

	public static TimelineCache getInstance() {
		return (TimelineCache) AbstractCache.getCacheInstanceForThisThread(TimelineCache.class);
	}

	public TimelineCache() {
		addPlugin(bucketPlugin);
		addPlugin(boundsPlugin);
	}

	/**
	 * Delivers the requested buckets together: at once if all are cached, otherwise after one
	 * TimelineGet for the missing ones.
	 */
	public synchronized int timelineBucketsGet(int massSpecId, long[] bucketIndexes, CacheListener listener) {
		long[] missingIndexes = Arrays.stream(bucketIndexes).filter(index -> !getCache().containsKey(new TimelineBucketCacheKey(massSpecId, index))).distinct().toArray();

		if (missingIndexes.length == 0) {
			TimelineDelivery delivery = TimelineBucketPlugin.createDelivery(getCache(), massSpecId, bucketIndexes, DatabaseConstants.EMPTY_DATE, DatabaseConstants.EMPTY_DATE);
			bucketPlugin.callbackGetCompleted(listener, Command.UNDEFINED_ID, delivery);
			return Command.UNDEFINED_ID;
		}

		return getObject(bucketPlugin, listener, massSpecId, bucketIndexes, missingIndexes, false, ++lastRequestId);
	}

	/**
	 * The server picks the buckets covering the most recent items and returns the initial view range.
	 */
	public synchronized int timelineInitialLoad(int massSpecId, CacheListener listener) {
		return getObject(bucketPlugin, listener, massSpecId, new long[0], new long[0], true, ++lastRequestId);
	}

	public int timelineBoundsGet(int massSpecId, CacheListener listener) {
		return getObject(boundsPlugin, listener, massSpecId);
	}
}
