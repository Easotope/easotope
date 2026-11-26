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

package org.easotope.framework.dbcore.events;

import java.util.Hashtable;
import java.util.function.Consumer;

import org.easotope.framework.dbcore.cmdprocessors.Event;

public class CoreStartup extends Event {
	private static final long serialVersionUID = 1L;

	private boolean isServerMode;
	private int lastServerVersion;
	private boolean reparseAcquisitions;
	private transient Consumer<String> upgradeProgressListener;

	public CoreStartup(boolean isServerMode, int lastServerVersion, boolean reparseAcquisitions, Consumer<String> upgradeProgressListener) {
		this.isServerMode = isServerMode;
		this.lastServerVersion = lastServerVersion;
		this.reparseAcquisitions = reparseAcquisitions;
		this.upgradeProgressListener = upgradeProgressListener;
	}

	public boolean getIsServerMode() {
		return isServerMode;
	}

	public int getLastServerVersion() {
		return lastServerVersion;
	}

	public boolean getReparseAcquisitions() {
		return reparseAcquisitions;
	}

	/** Receives a displayable message as each database upgrade step starts. */
	public Consumer<String> getUpgradeProgressListener() {
		return upgradeProgressListener;
	}

	@Override
	public boolean isAuthorized(Hashtable<String, Object> authenticationObjects) {
		return false;
	}
}
