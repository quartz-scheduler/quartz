/*
 * Copyright IBM Corp. 2027
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.quartz.core;

import java.util.ArrayList;
import java.util.List;

/**
 * The job classes that a scheduler may store and run, read from a comma
 * separated list. Each entry is one of:
 * <ul>
 * <li><code>com.myapp.ReportJob</code> - exactly this class</li>
 * <li><code>com.myapp.jobs.*</code> - the classes in this package</li>
 * <li><code>com.myapp.jobs.**</code> - the classes in this package and its
 * subpackages</li>
 * </ul>
 * A nested class is named as by {@link Class#getName()}, for example
 * <code>com.myapp.Jobs$Report</code>. Subclasses of a listed class are not
 * allowed unless they are listed too.
 */
public final class AllowedJobClasses {

    private final List<String> entries = new ArrayList<>();

    /**
     * @throws IllegalArgumentException
     *           if the list has no entries, or if an entry has a wildcard in any
     *           other place than the end of a package
     */
    public AllowedJobClasses(String list) {
        for (String part : list.split(",")) {
            String entry = part.trim();
            if (entry.isEmpty()) {
                continue;
            }
            String name = entry.replaceFirst("\\.\\*\\*?$", "");
            if (name.isEmpty() || name.indexOf('*') >= 0) {
                throw new IllegalArgumentException("Invalid job class or package: '" + entry + "'");
            }
            entries.add(entry);
        }
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("No job classes or packages in '" + list + "'");
        }
    }

    public boolean isAllowed(Class<?> jobClass) {
        String name = jobClass.getName();
        String packagePrefix = name.substring(0, name.lastIndexOf('.') + 1);
        for (String entry : entries) {
            if (entry.endsWith(".**")) {
                if (packagePrefix.startsWith(entry.substring(0, entry.length() - 2))) {
                    return true;
                }
            } else if (entry.endsWith(".*")) {
                if (packagePrefix.equals(entry.substring(0, entry.length() - 1))) {
                    return true;
                }
            } else if (name.equals(entry)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String toString() {
        return String.join(", ", entries);
    }
}
