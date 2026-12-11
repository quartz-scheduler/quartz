/* 
 * All content copyright Terracotta, Inc., unless otherwise indicated. All rights reserved.
 * Copyright IBM Corp. 2024, 2025
 * 
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not 
 * use this file except in compliance with the License. You may obtain a copy 
 * of the License at 
 * 
 *   http://www.apache.org/licenses/LICENSE-2.0 
 *   
 * Unless required by applicable law or agreed to in writing, software 
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT 
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the 
 * License for the specific language governing permissions and limitations 
 * under the License.
 * 
 */

package org.quartz.jobs.ee;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import javax.naming.ConfigurationException;
import javax.naming.Context;
import javax.naming.NamingException;

/**
 * <p>
 * JNDI support shared by the jobs in this package and its sub-packages.
 * </p>
 * 
 * <p>
 * The jobs take the JNDI <em>name</em> of the resource they work with from their
 * <code>JobDataMap</code>. A name that carries a URL scheme is not resolved by the
 * naming provider the job was configured with: <code>javax.naming</code> hands it to
 * the URL context factory for that scheme, so an <code>ldap:</code> or <code>rmi:</code>
 * name reaches a directory of the name's own choosing, and whatever
 * <code>javax.naming.Reference</code> that directory returns is turned into a live
 * object in this JVM. {@link #lookup(Context, String)} therefore accepts only names
 * with no scheme and names in the <code>java:</code> namespace, which is where a
 * container publishes its resources.
 * </p>
 * 
 * <p>
 * Deployments that genuinely address resources by URL can list the schemes they need,
 * comma separated, in the {@link #ALLOWED_JNDI_SCHEMES} system property.
 * </p>
 */
public final class JndiHelper {

    /**
     * System property holding the comma separated list of JNDI URL schemes that a job's
     * JNDI name may use, in addition to <code>java</code>. Empty by default.
     */
    public static final String ALLOWED_JNDI_SCHEMES = "org.quartz.jobs.ee.allowedJndiSchemes";

    private static final String JAVA_SCHEME = "java";

    private JndiHelper() {
    }

    /**
     * Look <code>name</code> up in <code>context</code>, refusing a name whose URL
     * scheme would take the lookup to another naming provider.
     * 
     * @param context
     *          the naming context configured for the job
     * @param name
     *          the JNDI name of the resource to look up
     * @return the object bound to <code>name</code>
     * @throws NamingException
     *           if the scheme is not permitted, or if the lookup itself fails
     */
    public static Object lookup(final Context context, final String name)
            throws NamingException {
        final String scheme = urlScheme(name);

        if ((scheme != null) && !JAVA_SCHEME.equalsIgnoreCase(scheme)
                && !allowedSchemes().contains(scheme.toLowerCase(Locale.US))) {
            throw new ConfigurationException("The JNDI name '" + name
                    + "' is a '" + scheme
                    + "' URL and would be resolved by that scheme's naming provider rather than this job's. Add '"
                    + scheme + "' to the system property '" + ALLOWED_JNDI_SCHEMES
                    + "' if the name is meant to be addressed that way.");
        }

        return context.lookup(name);
    }

    /**
     * The URL scheme <code>javax.naming</code> reads <code>name</code> as having, or
     * <code>null</code> when it has none. Mirrors
     * <code>javax.naming.spi.NamingManager.getURLScheme(String)</code>.
     */
    static String urlScheme(final String name) {

        if (name == null)
            return null;

        final int colon = name.indexOf(':');

        final int slash = name.indexOf('/');

        if ((colon > 0) && ((slash == -1) || (colon < slash)))
            return name.substring(0, colon);

        return null;
    }

    private static Set<String> allowedSchemes() {
        final String value = System.getProperty(ALLOWED_JNDI_SCHEMES);

        if ((value == null) || value.trim().isEmpty())
            return Collections.emptySet();

        final Set<String> schemes = new HashSet<String>();

        for (final String scheme : value.split(",")) {
            final String trimmed = scheme.trim();

            if (!trimmed.isEmpty())
                schemes.add(trimmed.toLowerCase(Locale.US));
        }

        return schemes;
    }

}
