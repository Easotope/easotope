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

package org.easotope.framework.core.util;

import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;
import java.security.CodeSource;
import java.security.ProtectionDomain;

public class TopDir {
	public static final String TOPDIR_FILE_MARKER = "topdir.txt";
	public static final String MACOS_TOPDIR_FILE_MARKER = "Resources";

	public static final String getPathToTopDir() throws URISyntaxException {
		File dir = new File(getDeepPath());

		while (dir != null && !dir.isDirectory()) {
			dir = dir.getParentFile();
		}

		while (dir != null) {
			for (File thisFile : dir.listFiles()) {
				if (thisFile.getName().equals(TOPDIR_FILE_MARKER)) {
					return dir.getPath();
				}

				if (thisFile.getName().equals(MACOS_TOPDIR_FILE_MARKER)) {
					return thisFile.getPath();
				}
			}

			dir = dir.getParentFile();
		}

		return null;
	}

	public static final String getDeepPath() throws URISyntaxException {
		ProtectionDomain protectionDomain = Platform.class.getProtectionDomain();
		CodeSource codeSource = protectionDomain.getCodeSource();
		URL url = codeSource.getLocation();
		return url.getFile();
	}
}
