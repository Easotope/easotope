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

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.List;

import org.easotope.framework.commands.Command;
import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.framework.dbcore.util.RawFileManager;
import org.easotope.shared.analysis.cache.timeline.TimelineBucket;
import org.easotope.shared.analysis.cache.timeline.TimelineBuckets;
import org.easotope.shared.analysis.cache.timeline.TimelineCorrInterval;
import org.easotope.shared.analysis.cache.timeline.TimelineQueries;
import org.easotope.shared.analysis.cache.timeline.TimelineQueries.Source;
import org.easotope.shared.analysis.cache.timeline.TimelineReplicate;
import org.easotope.shared.analysis.cache.timeline.TimelineScan;
import org.easotope.shared.analysis.cache.timeline.TimelineSession;
import org.easotope.shared.analysis.tables.CorrIntervalV2;
import org.easotope.shared.analysis.tables.Session;
import org.easotope.shared.rawdata.tables.ReplicateV2;
import org.easotope.shared.rawdata.tables.Sample;
import org.easotope.shared.rawdata.tables.ScanV3;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.dao.DaoManager;
import com.j256.ormlite.stmt.QueryBuilder;
import com.j256.ormlite.stmt.Where;
import com.j256.ormlite.support.ConnectionSource;

/**
 * Gets the contents of the requested time selector buckets for one mass spec. An initial load
 * instead picks the buckets covering the most recent items.
 */
public class TimelineGet extends Command {
	private static final long serialVersionUID = 1L;

	private static final int INITIAL_NUM_ITEMS = 30;
	private static final int MAX_IDS_PER_QUERY = 1000;

	private int massSpecId = DatabaseConstants.EMPTY_DB_ID;
	private boolean initialLoad = false;
	private long[] requestedBuckets = new long[0];

	private long initialStartDate = DatabaseConstants.EMPTY_DATE;
	private long initialEndDate = DatabaseConstants.EMPTY_DATE;
	private ArrayList<TimelineBucket> buckets = null;

	private transient TimelineQueries queries;

	@Override
	public boolean authenticate(ConnectionSource connectionSource, RawFileManager rawFileManager, Hashtable<String,Object> authenticationObjects) throws Exception {
		return true;
	}

	@Override
	public void execute(ConnectionSource connectionSource, RawFileManager rawFileManager, Hashtable<String,Object> authenticationObjects) throws Exception {
		queries = new TimelineQueries(connectionSource, authenticationObjects, massSpecId);

		long[] bucketsToLoad = requestedBuckets;

		if (initialLoad) {
			findInitialView();
			bucketsToLoad = new long[0];

			if (initialStartDate != DatabaseConstants.EMPTY_DATE) {
				long first = TimelineBuckets.index(initialStartDate);
				long last = TimelineBuckets.index(initialEndDate);
				bucketsToLoad = new long[(int) (last - first + 1)];

				for (int i=0; i<bucketsToLoad.length; i++) {
					bucketsToLoad[i] = first + i;
				}
			}
		}

		loadBuckets(connectionSource, bucketsToLoad);
	}

	private void findInitialView() throws SQLException {
		ArrayList<Long> newest = new ArrayList<Long>();
		long cutoff = DatabaseConstants.EMPTY_DATE;

		for (Source source : Source.values()) {
			newest.addAll(queries.dates(source, false, INITIAL_NUM_ITEMS, cutoff));
			Collections.sort(newest, Collections.reverseOrder());

			if (newest.size() >= INITIAL_NUM_ITEMS) {
				newest.subList(INITIAL_NUM_ITEMS, newest.size()).clear();
				cutoff = newest.get(INITIAL_NUM_ITEMS - 1);
			}
		}

		if (!newest.isEmpty()) {
			initialStartDate = newest.get(newest.size() - 1);
			initialEndDate = newest.get(0);
		}
	}

	private void loadBuckets(ConnectionSource connectionSource, long[] bucketsToLoad) throws SQLException {
		long[] sortedBucketsToLoad = Arrays.stream(bucketsToLoad).sorted().distinct().toArray();

		buckets = new ArrayList<TimelineBucket>();
		HashMap<Long,TimelineBucket> indexToBucket = new HashMap<Long,TimelineBucket>();

		for (long index : sortedBucketsToLoad) {
			TimelineBucket bucket = new TimelineBucket(massSpecId, index);
			buckets.add(bucket);
			indexToBucket.put(index, bucket);
		}

		HashMap<Integer,TimelineCorrInterval> idToCorrInterval = new HashMap<Integer,TimelineCorrInterval>();
		Dao<Session,Integer> sessionDao = DaoManager.createDao(connectionSource, Session.class);
		ArrayList<ReplicateV2> sampleReplicates = new ArrayList<ReplicateV2>();

		int runStart = 0;

		while (runStart < sortedBucketsToLoad.length) {
			int runEnd = runStart;

			while (runEnd + 1 < sortedBucketsToLoad.length && sortedBucketsToLoad[runEnd + 1] == sortedBucketsToLoad[runEnd] + 1) {
				runEnd++;
			}

			long firstIndex = sortedBucketsToLoad[runStart];
			long lastIndex = sortedBucketsToLoad[runEnd];
			long start = TimelineBuckets.start(firstIndex);
			long end = TimelineBuckets.end(lastIndex);

			QueryBuilder<CorrIntervalV2,Integer> corrIntervalQuery = queries.getCorrIntervalDao().queryBuilder();
			corrIntervalQuery.selectColumns(CorrIntervalV2.ID_FIELD_NAME, CorrIntervalV2.VALIDFROM_FIELD_NAME, CorrIntervalV2.VALIDUNTIL_FIELD_NAME, CorrIntervalV2.SESSIONS_FROM_RUNS_FIELD_NAME);
			corrIntervalQuery.orderBy(CorrIntervalV2.VALIDFROM_FIELD_NAME, true);
			Where<CorrIntervalV2,Integer> corrIntervalWhere = corrIntervalQuery.where();
			corrIntervalWhere.eq(CorrIntervalV2.MASSSPECID_FIELD_NAME, massSpecId);
			corrIntervalWhere.and();
			corrIntervalWhere.lt(CorrIntervalV2.VALIDFROM_FIELD_NAME, end);
			corrIntervalWhere.and();
			corrIntervalWhere.ge(CorrIntervalV2.VALIDUNTIL_FIELD_NAME, start);

			HashSet<Long> corrIntervalStarts = new HashSet<Long>();

			for (CorrIntervalV2 corrInterval : corrIntervalQuery.query()) {
				corrIntervalStarts.add(corrInterval.getValidFrom());
				TimelineCorrInterval item = idToCorrInterval.get(corrInterval.getId());

				if (item == null) {
					item = new TimelineCorrInterval(corrInterval.getId(), corrInterval.getValidFrom(), corrInterval.getValidUntil(), corrInterval.isSessionsFromRuns());
					idToCorrInterval.put(item.getId(), item);
				}

				long from = Math.max(firstIndex, TimelineBuckets.index(corrInterval.getValidFrom()));
				long to = Math.min(lastIndex, TimelineBuckets.index(corrInterval.getValidUntil()));

				for (long index = from; index <= to; index++) {
					indexToBucket.get(index).getCorrIntervals().add(item);
				}
			}

			QueryBuilder<Session,Integer> sessionQuery = sessionDao.queryBuilder();
			Where<Session,Integer> sessionWhere = sessionQuery.where();
			sessionWhere.eq(Session.MASSSPECID_FIELD_NAME, massSpecId);
			sessionWhere.and();
			sessionWhere.ge(Session.VALIDFROM_FIELD_NAME, start);
			sessionWhere.and();
			sessionWhere.lt(Session.VALIDFROM_FIELD_NAME, end);

			for (Session session : sessionQuery.query()) {
				// The interval marker already shows each interval's first session.
				if (!corrIntervalStarts.contains(session.getValidFrom())) {
					indexToBucket.get(TimelineBuckets.index(session.getValidFrom())).getSessions().add(new TimelineSession(session.getId(), session.getValidFrom()));
				}
			}

			sampleReplicates.addAll(queryReplicates(Source.SAMPLES, start, end));

			for (ReplicateV2 replicate : queryReplicates(Source.STANDARDS, start, end)) {
				TimelineReplicate item = new TimelineReplicate(replicate.getId(), replicate.getDate(), replicate.getUserId(), replicate.getSampleId(), null, replicate.getStandardId(), replicate.isDisabled());
				indexToBucket.get(TimelineBuckets.index(item.getDate())).getStandards().add(item);
			}

			QueryBuilder<ScanV3,Integer> scanQuery = queries.getScanDao().queryBuilder();
			scanQuery.selectColumns(ScanV3.ID_FIELD_NAME, ScanV3.DATE_FIELD_NAME, ScanV3.USERID_FIELD_NAME, ScanV3.DISABLED_FIELD_NAME);
			scanQuery.orderBy(ScanV3.DATE_FIELD_NAME, true);
			Where<ScanV3,Integer> scanWhere = scanQuery.where();
			scanWhere.eq(ScanV3.MASSSPECID_FIELD_NAME, massSpecId);
			scanWhere.and();
			scanWhere.ge(ScanV3.DATE_FIELD_NAME, start);
			scanWhere.and();
			scanWhere.lt(ScanV3.DATE_FIELD_NAME, end);

			for (ScanV3 scan : scanQuery.query()) {
				TimelineScan item = new TimelineScan(scan.getId(), scan.getDate(), scan.getUserId(), scan.isDisabled());
				indexToBucket.get(TimelineBuckets.index(item.getDate())).getScans().add(item);
			}

			runStart = runEnd + 1;
		}

		HashMap<Integer,String> sampleIdToName = sampleNames(connectionSource, sampleReplicates);

		for (ReplicateV2 replicate : sampleReplicates) {
			TimelineReplicate item = new TimelineReplicate(replicate.getId(), replicate.getDate(), replicate.getUserId(), replicate.getSampleId(), sampleIdToName.get(replicate.getSampleId()), replicate.getStandardId(), replicate.isDisabled());
			indexToBucket.get(TimelineBuckets.index(item.getDate())).getSamples().add(item);
		}
	}

	private List<ReplicateV2> queryReplicates(Source source, long start, long end) throws SQLException {
		QueryBuilder<ReplicateV2,Integer> queryBuilder = queries.getReplicateDao().queryBuilder();
		queryBuilder.selectColumns(ReplicateV2.ID_FIELD_NAME, ReplicateV2.DATE_FIELD_NAME, ReplicateV2.USERID_FIELD_NAME, ReplicateV2.SAMPLEID_FIELD_NAME, ReplicateV2.STANDARDID_FIELD_NAME, ReplicateV2.DISABLED_FIELD_NAME);
		queryBuilder.orderBy(ReplicateV2.DATE_FIELD_NAME, true);

		Where<ReplicateV2,Integer> where = queries.replicateWhere(queryBuilder, source);
		where.and();
		where.ge(ReplicateV2.DATE_FIELD_NAME, start);
		where.and();
		where.lt(ReplicateV2.DATE_FIELD_NAME, end);

		return queryBuilder.query();
	}

	private static HashMap<Integer,String> sampleNames(ConnectionSource connectionSource, List<ReplicateV2> sampleReplicates) throws SQLException {
		HashSet<Integer> sampleIds = new HashSet<Integer>();

		for (ReplicateV2 replicate : sampleReplicates) {
			sampleIds.add(replicate.getSampleId());
		}

		Dao<Sample,Integer> sampleDao = DaoManager.createDao(connectionSource, Sample.class);
		HashMap<Integer,String> sampleIdToName = new HashMap<Integer,String>();
		ArrayList<Integer> allIds = new ArrayList<Integer>(sampleIds);

		for (int i=0; i<allIds.size(); i+=MAX_IDS_PER_QUERY) {
			List<Integer> someIds = allIds.subList(i, Math.min(i + MAX_IDS_PER_QUERY, allIds.size()));

			QueryBuilder<Sample,Integer> queryBuilder = sampleDao.queryBuilder();
			queryBuilder.selectColumns(Sample.ID_FIELD_NAME, Sample.NAME_FIELD_NAME);
			queryBuilder.where().in(Sample.ID_FIELD_NAME, someIds);

			for (Sample sample : queryBuilder.query()) {
				sampleIdToName.put(sample.getId(), sample.getName());
			}
		}

		return sampleIdToName;
	}

	public int getMassSpecId() {
		return massSpecId;
	}

	public void setMassSpecId(int massSpecId) {
		this.massSpecId = massSpecId;
	}

	public boolean isInitialLoad() {
		return initialLoad;
	}

	public void setInitialLoad(boolean initialLoad) {
		this.initialLoad = initialLoad;
	}

	public long[] getRequestedBuckets() {
		return requestedBuckets;
	}

	public void setRequestedBuckets(long[] requestedBuckets) {
		this.requestedBuckets = requestedBuckets;
	}

	public long getInitialStartDate() {
		return initialStartDate;
	}

	public long getInitialEndDate() {
		return initialEndDate;
	}

	public ArrayList<TimelineBucket> getBuckets() {
		return buckets;
	}
}
