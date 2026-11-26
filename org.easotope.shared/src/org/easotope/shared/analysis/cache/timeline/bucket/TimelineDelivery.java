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

import org.easotope.shared.analysis.cache.timeline.TimelineBucket;

/**
 * The answer to one bucket request: the buckets sorted by index. The initial dates are
 * EMPTY_DATE except for an initial load.
 */
public class TimelineDelivery {
	private int massSpecId;
	private ArrayList<TimelineBucket> buckets;
	private long initialStartDate;
	private long initialEndDate;

	public TimelineDelivery(int massSpecId, ArrayList<TimelineBucket> buckets, long initialStartDate, long initialEndDate) {
		this.massSpecId = massSpecId;
		this.buckets = buckets;
		this.initialStartDate = initialStartDate;
		this.initialEndDate = initialEndDate;
	}

	public int getMassSpecId() {
		return massSpecId;
	}

	public ArrayList<TimelineBucket> getBuckets() {
		return buckets;
	}

	public long getInitialStartDate() {
		return initialStartDate;
	}

	public long getInitialEndDate() {
		return initialEndDate;
	}
}
