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

import java.io.Serializable;
import java.util.ArrayList;

public class TimelineBucket implements Serializable {
	private static final long serialVersionUID = 1L;

	private int massSpecId;
	private long index;
	private ArrayList<TimelineCorrInterval> corrIntervals = new ArrayList<TimelineCorrInterval>();
	private ArrayList<TimelineSession> sessions = new ArrayList<TimelineSession>();
	private ArrayList<TimelineReplicate> samples = new ArrayList<TimelineReplicate>();
	private ArrayList<TimelineReplicate> standards = new ArrayList<TimelineReplicate>();
	private ArrayList<TimelineScan> scans = new ArrayList<TimelineScan>();

	public TimelineBucket(int massSpecId, long index) {
		this.massSpecId = massSpecId;
		this.index = index;
	}

	public int getMassSpecId() {
		return massSpecId;
	}

	public long getIndex() {
		return index;
	}

	public ArrayList<TimelineCorrInterval> getCorrIntervals() {
		return corrIntervals;
	}

	public ArrayList<TimelineSession> getSessions() {
		return sessions;
	}

	public ArrayList<TimelineReplicate> getSamples() {
		return samples;
	}

	public ArrayList<TimelineReplicate> getStandards() {
		return standards;
	}

	public ArrayList<TimelineScan> getScans() {
		return scans;
	}
}
