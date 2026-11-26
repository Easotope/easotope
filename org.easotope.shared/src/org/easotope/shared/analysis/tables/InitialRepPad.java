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

package org.easotope.shared.analysis.tables;

import org.easotope.framework.dbcore.tables.TableObjectWithIntegerId;
import org.easotope.shared.core.scratchpad.ReplicatePad;
import org.easotope.shared.core.scratchpad.ScratchPad;

import com.j256.ormlite.field.DataType;
import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.table.DatabaseTable;

@DatabaseTable(tableName=InitialRepPad.TABLE_NAME)
public class InitialRepPad extends TableObjectWithIntegerId {
	private static final long serialVersionUID = 1L;

	public static final String TABLE_NAME = "INITIALREPPAD_V0";
	public static final String REPLICATE_ID_FIELD_NAME = "REPLICATEID";
	public static final String SCRATCH_PAD_FIELD_NAME = "SCRATCHPAD";

	@DatabaseField(columnName=REPLICATE_ID_FIELD_NAME, uniqueIndex=true)
	public int replicateId;
	@DatabaseField(columnName=SCRATCH_PAD_FIELD_NAME, dataType=DataType.SERIALIZABLE)
	public ScratchPad<ReplicatePad> scratchPad;

	public InitialRepPad() { }

	public InitialRepPad(int replicateId, ScratchPad<ReplicatePad> scratchPad) {
		this.replicateId = replicateId;
		this.scratchPad = scratchPad;
	}

	public int getReplicateId() {
		return replicateId;
	}

	public void setReplicateId(int replicateId) {
		this.replicateId = replicateId;
	}

	public ScratchPad<ReplicatePad> getScratchPad() {
		return scratchPad;
	}

	public void setScratchPad(ScratchPad<ReplicatePad> scratchPad) {
		this.scratchPad = scratchPad;
	}
}
