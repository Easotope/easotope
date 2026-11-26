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

package org.easotope.shared.math;

import java.util.ArrayList;
import java.util.HashMap;

import org.apache.commons.math3.distribution.TDistribution;

public class Statistics {
	// Constructing a TDistribution dominates the cost of a confidence interval. Per thread, so
	// calculation threads share no mutable state. Never cleared, but bounded: keys are the confidence
	// level's probability (one per level used) and degrees of freedom (child counts of a pad, small).
	private static final ThreadLocal<HashMap<Double,HashMap<Integer,Double>>> criticalValues = ThreadLocal.withInitial(HashMap::new);

	private ArrayList<Double> numbers = new ArrayList<Double>();

	public void addNumber(double number) {
		numbers.add(number);
	}
	
	public void addNumbers(Double[] array) {
		for (Double value : array) {
			if (value != null) {
				numbers.add(value);
			}
		}
	}

	public int getSampleSize() {
		return numbers.size();
	}

	public double getMean() {
		if (getSampleSize() == 0) {
			return Double.NaN;
		}

		double total = 0;
		
		for (double number : numbers) {
			total += number;
		}
		
		return total / numbers.size();
	}

//	public double getStandardDeviationPopulation() {
//		if (getSampleSize() < 1) {
//			return Double.NaN;
//		}
//
//		return Math.sqrt(getSumOfSquares() / getSampleSize());
//	}

	public double getStandardDeviationSample() {
		if (getSampleSize() < 2) {
			return Double.NaN;
		}

		return Math.sqrt(getSumOfSquares() / (getSampleSize()-1));
	}

	public double getStandardErrorSample() {
		if (getSampleSize() < 2) {
			return Double.NaN;
		}

		return getStandardDeviationSample() / Math.sqrt(getSampleSize());
	}

	public double getConfidenceIntervalSample(double confidenceLevel) {
		final double probability = 1 - ((1-(confidenceLevel/100.0)) / 2);

		if (getSampleSize() < 2) {
			return Double.NaN;
		}
        
        double critVal = criticalValues.get()
            .computeIfAbsent(probability, p -> new HashMap<Integer,Double>())
            .computeIfAbsent(getSampleSize() - 1, degreesOfFreedom -> new TDistribution(degreesOfFreedom).inverseCumulativeProbability(probability));
        return critVal * getStandardErrorSample();
	}

	private double getSumOfSquares() {
		double mean = getMean();
		double total = 0;

		for (double number : numbers) {
			total += (number - mean) * (number - mean);
		}
		
		return total;
	}
}
