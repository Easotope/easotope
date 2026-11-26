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

package org.easotope.client.analysis.part.analysis.replicate.timeselector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;

import org.easotope.framework.commands.Command;
import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.shared.analysis.cache.timeline.TimelineBucket;
import org.easotope.shared.analysis.cache.timeline.TimelineBuckets;
import org.easotope.shared.analysis.cache.timeline.bucket.TimelineDelivery;

/**
 * Decides which buckets of one mass spec to request and in what order: those covering the view
 * plus one view width on each side, in batches, with a limit on the batches in flight. Visible
 * buckets come first, latest first, because the timeline opens on the latest data. Has no SWT, so
 * the widget does the timing and the sending.
 */
public class BucketLoader {
	static final int BATCH_SIZE = 12;
	static final int MAX_BATCHES_IN_FLIGHT = 2;

	static class Batch {
		private long[] indexes;
		private int commandId = Command.UNDEFINED_ID;

		private Batch(long[] indexes) {
			this.indexes = indexes;
		}

		long[] getIndexes() {
			return indexes;
		}
	}

	private int massSpecId;
	private HashMap<Long,TimelineBucket> heldBuckets = new HashMap<Long,TimelineBucket>();
	private ArrayList<Batch> batchesInFlight = new ArrayList<Batch>();
	private LinkedList<long[]> queuedBatches = new LinkedList<long[]>();

	BucketLoader(int massSpecId) {
		this.massSpecId = massSpecId;
	}

	int getMassSpecId() {
		return massSpecId;
	}

	/**
	 * Replaces the queued batches with the ones this view needs. Buckets whose request failed are
	 * neither held nor in flight, so they are tried again here.
	 */
	void planView(long viewStartDate, long viewEndDate, long firstDateForMassSpec, long lastDateForMassSpec) {
		queuedBatches.clear();

		if (firstDateForMassSpec == DatabaseConstants.EMPTY_DATE) {
			return;
		}

		long margin = viewEndDate - viewStartDate;
		long wantedStartDate = Math.max(firstDateForMassSpec, viewStartDate - margin);
		long wantedEndDate = Math.min(lastDateForMassSpec, viewEndDate + margin);

		if (wantedStartDate > wantedEndDate) {
			return;
		}

		HashSet<Long> indexesInFlight = new HashSet<Long>();

		for (Batch batch : batchesInFlight) {
			for (long index : batch.indexes) {
				indexesInFlight.add(index);
			}
		}

		ArrayList<Long> missingIndexes = new ArrayList<Long>();

		for (long index = TimelineBuckets.index(wantedStartDate); index <= TimelineBuckets.index(wantedEndDate); index++) {
			if (!heldBuckets.containsKey(index) && !indexesInFlight.contains(index)) {
				missingIndexes.add(index);
			}
		}

		long firstVisibleIndex = TimelineBuckets.index(viewStartDate);
		long lastVisibleIndex = TimelineBuckets.index(viewEndDate);

		missingIndexes.sort((a, b) -> {
			boolean aVisible = a >= firstVisibleIndex && a <= lastVisibleIndex;
			boolean bVisible = b >= firstVisibleIndex && b <= lastVisibleIndex;
			return (aVisible != bVisible) ? (aVisible ? -1 : 1) : Long.compare(b, a);
		});

		for (int i=0; i<missingIndexes.size(); i+=BATCH_SIZE) {
			List<Long> someIndexes = missingIndexes.subList(i, Math.min(i + BATCH_SIZE, missingIndexes.size()));
			queuedBatches.add(someIndexes.stream().mapToLong(Long::longValue).toArray());
		}
	}

	/**
	 * Returns null when nothing is queued or too many batches are in flight.
	 */
	Batch nextBatch() {
		if (queuedBatches.isEmpty() || batchesInFlight.size() >= MAX_BATCHES_IN_FLIGHT) {
			return null;
		}

		Batch batch = new Batch(queuedBatches.removeFirst());
		batchesInFlight.add(batch);

		return batch;
	}

	/**
	 * A batch the cache answered at once has already been delivered, so it is no longer in flight.
	 */
	void batchSent(Batch batch, int commandId) {
		if (commandId == Command.UNDEFINED_ID) {
			batchesInFlight.remove(batch);
		} else {
			batch.commandId = commandId;
		}
	}

	void delivered(int commandId, TimelineDelivery delivery) {
		for (TimelineBucket bucket : delivery.getBuckets()) {
			heldBuckets.put(bucket.getIndex(), bucket);
		}

		if (commandId != Command.UNDEFINED_ID) {
			batchesInFlight.removeIf(batch -> batch.commandId == commandId);
		}
	}

	/**
	 * Returns false if the request wasn't one of this loader's batches.
	 */
	boolean failed(int commandId) {
		return batchesInFlight.removeIf(batch -> batch.commandId == commandId);
	}

	/**
	 * Returns false if the bucket isn't held, in which case it is ignored.
	 */
	boolean updated(TimelineBucket bucket) {
		if (!heldBuckets.containsKey(bucket.getIndex())) {
			return false;
		}

		heldBuckets.put(bucket.getIndex(), bucket);
		return true;
	}

	boolean isHeld(long index) {
		return heldBuckets.containsKey(index);
	}

	Collection<TimelineBucket> getHeldBuckets() {
		return heldBuckets.values();
	}
}
