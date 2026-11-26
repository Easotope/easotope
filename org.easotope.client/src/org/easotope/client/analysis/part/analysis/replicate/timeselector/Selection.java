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

import java.util.Objects;

import org.easotope.client.core.ColorCache;
import org.easotope.framework.dbcore.DatabaseConstants;
import org.easotope.shared.analysis.cache.timeline.TimelineCorrInterval;
import org.easotope.shared.analysis.cache.timeline.TimelineReplicate;
import org.eclipse.swt.graphics.GC;

public class Selection {
	private CoordinateTransform coordinateTransform;
	private RenderableItems renderableItems;
	private YAxisTypes yAxisTypes;

	private TimelineReplicate replicate = null;
	private TimelineCorrInterval corrInterval = null;

	Selection(CoordinateTransform coordinateTransform, RenderableItems renderableItems, YAxisTypes yAxisTypes) {
		this.coordinateTransform = coordinateTransform;
		this.renderableItems = renderableItems;
		this.yAxisTypes = yAxisTypes;
	}

	void setSelection(TimelineReplicate replicate) {
		this.replicate = replicate;
		this.corrInterval = (replicate != null) ? renderableItems.getCorrIntervalForDate(replicate.getDate()) : null;
	}

	void reset() {
		replicate = null;
		corrInterval = null;
	}

	TimelineCorrInterval getCorrInterval() {
		return corrInterval;
	}

	TimelineReplicate getReplicate() {
		return replicate;
	}

	/**
	 * Looks the selected replicate up again after the buckets change. It is deselected if it's no
	 * longer in a held bucket. Returns true if the selected ids changed.
	 */
	boolean refresh() {
		if (replicate == null) {
			return false;
		}

		Integer oldCorrIntervalId = (corrInterval != null) ? corrInterval.getId() : null;
		setSelection(renderableItems.getReplicate(replicate.getId()));
		Integer newCorrIntervalId = (corrInterval != null) ? corrInterval.getId() : null;

		return replicate == null || !Objects.equals(oldCorrIntervalId, newCorrIntervalId);
	}

	void renderSelection(GC gc, int canvasSizeX) {
		gc.setBackground(ColorCache.getColor(gc.getDevice(), ColorCache.LIGHT_GREY));

		if (corrInterval != null) {
			int startX = Math.max(-1, coordinateTransform.timeInMinutesToPixelX((int) (corrInterval.getValidFrom() / 1000 / 60)));
			int endX = (corrInterval.getValidUntil() == DatabaseConstants.MAX_DATE) ? canvasSizeX : Math.min(canvasSizeX, coordinateTransform.timeInMinutesToPixelX((int) (corrInterval.getValidUntil() / 1000 / 60)));

			gc.fillRectangle(startX, 0, endX - startX, yAxisTypes.getCorrIntervalBaseY());
		}

		if (replicate != null) {
			int x = coordinateTransform.timeInMinutesToPixelX((int) (replicate.getDate() / 1000 / 60));
			gc.drawLine(x, 0, x, yAxisTypes.getCorrIntervalBaseY());
		}
	}
}
