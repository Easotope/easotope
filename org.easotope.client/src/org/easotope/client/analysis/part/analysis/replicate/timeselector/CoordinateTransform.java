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

import org.easotope.client.core.Transform2D;


public class CoordinateTransform {
	/**
	 * Pixels kept free at each end of the data range, so that a marker drawn wider than one
	 * pixel at the first or last time isn't cut off by the canvas edge.
	 */
	public static final int EDGE_PIXELS = 1;

	private double[] tempPoint = new double[] { 0.0d, 0.0d };

	private int canvasMaxX;
	private int startTimeInMinutes;
	private int endTimeInMinutes;

	private Transform2D mainTransform = null;

	private double magnification = Double.NaN;
	private int magnifyAroundMouseX;
	private double minimumAllowableMagnification = Double.NaN;
	private Transform2D magnificationTransform = null;

	void reset() {
		mainTransform = null;
	}

	public boolean isReady() {
		return mainTransform != null;
	}

	void initTransform(int canvasSizeX, int startTimeInMinutes, int endTimeInMinutes, int timeInMinutesAtFirstPixel, int timeInMinutesAtLastPixel) {
		this.canvasMaxX = canvasSizeX - 1;
		this.startTimeInMinutes = startTimeInMinutes;
		this.endTimeInMinutes = endTimeInMinutes;

		mainTransform = new Transform2D();
		updateVisibleDataRange(timeInMinutesAtFirstPixel, timeInMinutesAtLastPixel);
	}

	void updateCanvasSizeX(int canvasSizeX) {
		tempPoint[0] = EDGE_PIXELS + 0.5d;
		mainTransform.inverseTransform(tempPoint);
		double tempTimeInMinutesAtFirstPixel = tempPoint[0];

		tempPoint[0] = canvasMaxX - EDGE_PIXELS + 0.5d;
		mainTransform.inverseTransform(tempPoint);
		double tempTimeInMinutesAtLastPixel = tempPoint[0];

		canvasMaxX = canvasSizeX - 1;

		updateVisibleDataRange(tempTimeInMinutesAtFirstPixel, tempTimeInMinutesAtLastPixel);
	}

	/**
	 * The range can shrink as well as grow. The view is moved, or narrowed, to stay inside it.
	 */
	void setDataRange(int startTimeInMinutes, int endTimeInMinutes) {
		this.startTimeInMinutes = startTimeInMinutes;
		this.endTimeInMinutes = endTimeInMinutes;

		if (pixelXToTimeInMinutes(canvasMaxX - EDGE_PIXELS) - pixelXToTimeInMinutes(EDGE_PIXELS) > endTimeInMinutes - startTimeInMinutes) {
			updateVisibleDataRange(startTimeInMinutes, endTimeInMinutes);
		} else {
			forceEndPoints(mainTransform);
		}
	}

	int getStartTimeInMinutes() {
		return startTimeInMinutes;
	}

	int getEndTimeInMinutes() {
		return endTimeInMinutes;
	}

	void updateVisibleDataRange(double timeInMinutesAtFirstPixel, double timeInMinutesAtLastPixel) {
		mainTransform.identity();

		double scaleX = (double) Math.max(1, canvasMaxX - 2 * EDGE_PIXELS) / (timeInMinutesAtLastPixel - timeInMinutesAtFirstPixel);
		mainTransform.scale(scaleX, 1.0d);
		mainTransform.translate(-timeInMinutesAtFirstPixel + (EDGE_PIXELS + 0.5d) / scaleX, 0);

		magnification = Double.NaN;
		magnificationTransform = null;
	}

	void gestureBegin(int mouseX) {
		magnifyAroundMouseX = mouseX;

		tempPoint[0] = EDGE_PIXELS + 0.5d;
		mainTransform.inverseTransform(tempPoint);
		double startTimeX = tempPoint[0];

		tempPoint[0] = (double) canvasMaxX - EDGE_PIXELS + 0.5d;
		mainTransform.inverseTransform(tempPoint);
		double endTimeX = tempPoint[0];

		minimumAllowableMagnification = (endTimeX - startTimeX) / (endTimeInMinutes - startTimeInMinutes);
	}

	public void gestureMagnify(double magnification) {
		this.magnification = Math.max(minimumAllowableMagnification, magnification);
		magnificationTransform = null;
	}

	/**
	 * Moves the content by this many pixels. Positive moves it right, showing earlier times.
	 */
	void pan(double pixels) {
		tempPoint[0] = 0.0d;
		mainTransform.inverseTransform(tempPoint);
		double timeInMinutesAtZeroPixel = tempPoint[0];

		tempPoint[0] = 1.0d;
		mainTransform.inverseTransform(tempPoint);
		double timeInMinutesAtOnePixel = tempPoint[0];

		mainTransform.translate((timeInMinutesAtOnePixel - timeInMinutesAtZeroPixel) * pixels, 0.0d);

		forceEndPoints(mainTransform);
	}

	public void gestureEnd() {
		if (!Double.isNaN(magnification)) {
			magnifyTransform(mainTransform);
			magnification = Double.NaN;
		}
	}

	private void magnifyTransform(Transform2D transform) {
		tempPoint[0] = magnifyAroundMouseX + 0.5d;
		transform.inverseTransform(tempPoint);

		transform.translate(tempPoint[0], 0.0d);
		transform.scale((double) magnification, 1.0d);
		transform.translate(-tempPoint[0], 0.0d);

		forceEndPoints(transform);
	}

	private void forceEndPoints(Transform2D transform) {
		tempPoint[0] = EDGE_PIXELS + 0.5d;
		transform.inverseTransform(tempPoint);
		double tempTimeInMinutesAtFirstPixel = tempPoint[0];

		if (tempTimeInMinutesAtFirstPixel < startTimeInMinutes) {
			transform.translate(tempTimeInMinutesAtFirstPixel - startTimeInMinutes, 0);
		}

		tempPoint[0] = canvasMaxX - EDGE_PIXELS + 0.5d;
		transform.inverseTransform(tempPoint);
		double tempTimeInMinutesAtLastPixel = tempPoint[0];

		if (tempTimeInMinutesAtLastPixel > endTimeInMinutes) {
			transform.translate(tempTimeInMinutesAtLastPixel - endTimeInMinutes, 0);
		}
	}

	public int timeInMinutesToPixelX(int timeInMinutes) {
		Transform2D currentTransform = getCurrentTransform();
		tempPoint[0] = (double) timeInMinutes;
		currentTransform.transform(tempPoint);
		return (int) tempPoint[0];
	}

	public int pixelXToTimeInMinutes(int pixelX) {
		Transform2D currentTransform = getCurrentTransform();
		tempPoint[0] = pixelX + 0.5d;
		currentTransform.inverseTransform(tempPoint);
		return (int) tempPoint[0];
	}

	private Transform2D getCurrentTransform() {
		if (!Double.isNaN(magnification)) {
			if (magnificationTransform == null) {
				magnificationTransform = new Transform2D(mainTransform);
				magnifyTransform(magnificationTransform);
			}

			return magnificationTransform;
		}

		return mainTransform;
	}
}
