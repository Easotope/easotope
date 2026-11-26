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

package org.easotope.framework.core.network;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;

import org.easotope.framework.core.logging.Log;
import org.easotope.framework.core.logging.Log.Level;

public class Serialization {
	// A peer can send any serializable object graph; readObject() instantiates classes and runs their
	// readObject/readResolve before the caller ever casts the result to Command. Without a filter, a
	// "gadget" graph built from classes on the classpath can execute code during deserialization. Only
	// Easotope's own types plus the plain JDK value/collection types the protocol actually carries are
	// allowed; every other class is refused. Applied to both directions, since both the server (reading
	// commands) and the client (reading results/events) deserialize through here.
	private static final ObjectInputFilter FILTER = Serialization::check;

	private static ObjectInputFilter.Status check(ObjectInputFilter.FilterInfo info) {
		Class<?> clazz = info.serialClass();

		if (clazz == null) {
			return ObjectInputFilter.Status.UNDECIDED;
		}

		while (clazz.isArray()) {
			clazz = clazz.getComponentType();
		}

		if (clazz.isPrimitive() || isAllowed(clazz.getName())) {
			return ObjectInputFilter.Status.ALLOWED;
		}

		Log.getInstance().log(Level.INFO, Serialization.class, "Refused to deserialize class " + clazz.getName());
		return ObjectInputFilter.Status.REJECTED;
	}

	private static boolean isAllowed(String name) {
		if (name.startsWith("org.easotope.")) {
			return true;
		}

		// a direct member of one of these packages (inner classes included, subpackages not): the JDK
		// value, wrapper and container types the domain objects are built from. None of these execute
		// anything on their own during deserialization, and their contents are filtered in turn.
		for (String pkg : new String[] { "java.lang.", "java.util.", "java.math." }) {
			if (name.startsWith(pkg) && name.indexOf('.', pkg.length()) == -1) {
				return true;
			}
		}

		return false;
	}

	public static byte[] objectToBytes(Serializable object) throws IOException {
		ByteArrayOutputStream byteArrayOutputStream = null;

		byteArrayOutputStream = new ByteArrayOutputStream();
		ObjectOutputStream objectOutputStream = new ObjectOutputStream(byteArrayOutputStream);
		objectOutputStream.writeObject(object);
		objectOutputStream.close();

		return byteArrayOutputStream.toByteArray();
	}

	public static Serializable bytesToObject(byte[] bytes) throws IOException, ClassNotFoundException {
		ObjectInputStream objectInputStream = new ObjectInputStream(new ByteArrayInputStream(bytes));
		objectInputStream.setObjectInputFilter(FILTER);
		Serializable object = (Serializable) objectInputStream.readObject();
		objectInputStream.close();

		return object;
	}
}
