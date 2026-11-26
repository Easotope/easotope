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

package org.easotope.client.analysis.part.analysis.replicate.timeselector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;

import org.easotope.shared.analysis.cache.timeline.TimelineBucket;
import org.easotope.shared.analysis.cache.timeline.TimelineCorrInterval;
import org.easotope.shared.analysis.cache.timeline.TimelineReplicate;
import org.easotope.shared.analysis.cache.timeline.TimelineScan;
import org.easotope.shared.analysis.cache.timeline.TimelineSession;

public class RenderableItems {
	private DateAndObject[] sortedRenderableItems = new DateAndObject[0];
	private HashMap<Integer,TimelineReplicate> idToReplicate = new HashMap<Integer,TimelineReplicate>();
	private HashMap<Integer,TimelineCorrInterval> idToCorrInterval = new HashMap<Integer,TimelineCorrInterval>();

	void reset() {
		sortedRenderableItems = new DateAndObject[0];
		idToReplicate.clear();
		idToCorrInterval.clear();
	}

	/**
	 * An interval appears in every bucket it overlaps, so it is kept once, by id.
	 */
	void setBuckets(Collection<TimelineBucket> buckets) {
		reset();

		ArrayList<DateAndObject> list = new ArrayList<DateAndObject>();

		for (TimelineBucket bucket : buckets) {
			for (TimelineCorrInterval corrInterval : bucket.getCorrIntervals()) {
				if (!idToCorrInterval.containsKey(corrInterval.getId())) {
					idToCorrInterval.put(corrInterval.getId(), corrInterval);
					list.add(new DateAndObject(corrInterval.getValidFrom(), corrInterval));
				}
			}

			for (TimelineSession session : bucket.getSessions()) {
				list.add(new DateAndObject(session.getValidFrom(), session));
			}

			for (TimelineReplicate replicate : bucket.getSamples()) {
				list.add(new DateAndObject(replicate.getDate(), replicate));
				idToReplicate.put(replicate.getId(), replicate);
			}

			for (TimelineReplicate replicate : bucket.getStandards()) {
				list.add(new DateAndObject(replicate.getDate(), replicate));
				idToReplicate.put(replicate.getId(), replicate);
			}

			for (TimelineScan scan : bucket.getScans()) {
				list.add(new DateAndObject(scan.getDate(), scan));
			}
		}

		sortedRenderableItems = list.toArray(new DateAndObject[list.size()]);
		Arrays.sort(sortedRenderableItems);
	}

	DateAndObject[] getSortedRenderableItems() {
		return sortedRenderableItems;
	}

	TimelineCorrInterval getCorrIntervalForDate(long date) {
		TimelineCorrInterval bestChoice = null;

		for (TimelineCorrInterval corrInterval : idToCorrInterval.values()) {
			if (corrInterval.getValidFrom() <= date && date <= corrInterval.getValidUntil() && (bestChoice == null || corrInterval.getValidFrom() > bestChoice.getValidFrom())) {
				bestChoice = corrInterval;
			}
		}

		return bestChoice;
	}

	TimelineReplicate getReplicate(int replicateId) {
		return idToReplicate.get(replicateId);
	}
}
