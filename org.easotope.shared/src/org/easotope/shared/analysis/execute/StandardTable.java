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

package org.easotope.shared.analysis.execute;

import java.util.Arrays;

import org.easotope.framework.core.global.OptionsInfo;
import org.easotope.shared.analysis.execute.RepStepCalculator.StandardCategory;
import org.easotope.shared.analysis.execute.RepStepCalculator.StandardVerifier;
import org.easotope.shared.analysis.execute.RepStepCalculator.WindowType;
import org.easotope.shared.core.scratchpad.ReplicatePad;

/**
 * The standards of one step's scratch pad, classified and with the step's input values read once,
 * so that each target's window costs index arithmetic instead of pad reads. Windows come out in
 * the same order as RepStepCalculator.getStandardReplicatePads, so fits over them are unchanged.
 */
public class StandardTable {
	private ReplicatePad[] replicatePads;
	private StandardCategory[] categories;
	private Double[][] values;

	StandardTable(RepStepCalculator stepCalculator, ReplicatePad[] replicatePads, StandardVerifier standardVerifier, String[] inputLabels) {
		this.replicatePads = replicatePads;

		categories = new StandardCategory[replicatePads.length];
		values = new Double[replicatePads.length][];

		for (int i=0; i<replicatePads.length; i++) {
			categories[i] = stepCalculator.categorize(replicatePads[i], standardVerifier);

			if (categories[i] != StandardCategory.USABLE && categories[i] != StandardCategory.DISABLED) {
				continue;
			}

			values[i] = new Double[inputLabels.length];

			for (int j=0; j<inputLabels.length; j++) {
				values[i][j] = stepCalculator.getDouble(replicatePads[i], inputLabels[j]);
			}
		}
	}

	public ReplicatePad getReplicatePad(int padNumber) {
		return replicatePads[padNumber];
	}

	/** The value of inputLabels[column] on that standard, as getDouble returned it. */
	public Double getValue(int padNumber, int column) {
		return values[padNumber][column];
	}

	public StandardWindow getWindow(int targetPadNumber, WindowType windowType, int minNumStandardsBeforeAfter) {
		StandardWindow window = new StandardWindow();

		switch (windowType) {
			case Batch:
				break;

			case CorrInterval:
				boolean includeStds = OptionsInfo.getInstance().getOptions().isIncludeStds();

				for (int i=0; i<replicatePads.length; i++) {
					if (!includeStds && i == targetPadNumber) {
						continue;
					}

					window.add(i);
				}

				break;

			case Window:
				int cursorBefore = targetPadNumber - 1;

				while (cursorBefore >= 0 && window.numUsable < minNumStandardsBeforeAfter) {
					window.add(cursorBefore);
					cursorBefore--;
				}

				int cursorAfter = targetPadNumber + 1;
				int numFoundBefore = window.numUsable;

				while (cursorAfter < replicatePads.length && window.numUsable < minNumStandardsBeforeAfter + numFoundBefore) {
					window.add(cursorAfter);
					cursorAfter++;
				}

				break;
		}

		return window;
	}

	/** Pad numbers of a target's usable and disabled standards, in the order the window visits them. */
	public class StandardWindow {
		private int[] usable = new int[16];
		private int numUsable = 0;
		private int[] disabled = new int[4];
		private int numDisabled = 0;

		private void add(int padNumber) {
			if (categories[padNumber] == StandardCategory.USABLE) {
				if (numUsable == usable.length) {
					usable = Arrays.copyOf(usable, numUsable * 2);
				}

				usable[numUsable++] = padNumber;

			} else if (categories[padNumber] == StandardCategory.DISABLED) {
				if (numDisabled == disabled.length) {
					disabled = Arrays.copyOf(disabled, numDisabled * 2);
				}

				disabled[numDisabled++] = padNumber;
			}
		}

		public int[] getUsable() {
			return Arrays.copyOf(usable, numUsable);
		}

		public int[] getDisabled() {
			return Arrays.copyOf(disabled, numDisabled);
		}
	}
}
