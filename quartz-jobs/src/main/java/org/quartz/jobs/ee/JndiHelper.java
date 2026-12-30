/*
 * All content copyright Terracotta, Inc., unless otherwise indicated. All rights reserved.
 * Copyright IBM Corp. 2024, 2025
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy
 * of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */

package org.quartz.jobs.ee;

import java.util.Hashtable;

import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;

import org.quartz.JobDataMap;

/**
 * JNDI support for the jobs in this package and its sub-packages.
 *
 * <p>
 * Job data is treated as untrusted: lookup names, provider URLs and
 * {@code java.naming.factory.initial} class names read from a
 * <code>JobDataMap</code> are all validated before use. See
 * {@link org.quartz.utils.JndiHelper} for the allowlist system properties and
 * the security rules applied.
 * </p>
 */
public final class JndiHelper {

    /** See {@link org.quartz.utils.JndiHelper#ALLOWED_JNDI_SCHEMES}. */
    public static final String ALLOWED_JNDI_SCHEMES = org.quartz.utils.JndiHelper.ALLOWED_JNDI_SCHEMES;

    /** See {@link org.quartz.utils.JndiHelper#ALLOWED_JNDI_FACTORY_CLASSES}. */
    public static final String ALLOWED_JNDI_FACTORY_CLASSES =
            org.quartz.utils.JndiHelper.ALLOWED_JNDI_FACTORY_CLASSES;

    private JndiHelper() {
    }

    /**
     * Looks up <code>name</code> after validating it with
     * {@link org.quartz.utils.JndiHelper#lookup(Context, String)}.
     *
     * @param context the naming context to use
     * @param name the JNDI name to look up
     * @return the object bound to <code>name</code>
     * @throws NamingException if the name is rejected or the lookup fails
     */
    public static Object lookup(final Context context, final String name) throws NamingException {
        return org.quartz.utils.JndiHelper.lookup(context, name);
    }

    /**
     * Creates an <code>InitialContext</code> from the supported JNDI properties
     * in <code>dataMap</code>, validating the provider URL and explicit
     * initial-context factory before the context is created.
     *
     * @param dataMap the job data map holding the JNDI environment properties
     * @return the new <code>InitialContext</code>
     * @throws NamingException if the properties are rejected or the context cannot be created
     */
    public static InitialContext getInitialContext(final JobDataMap dataMap) throws NamingException {
        final Hashtable<String, String> params = new Hashtable<>(4);

        final String initialContextFactory = dataMap.getString(Context.INITIAL_CONTEXT_FACTORY);
        if (initialContextFactory != null) {
            org.quartz.utils.JndiHelper.validateInitialContextFactory(initialContextFactory);
            params.put(Context.INITIAL_CONTEXT_FACTORY, initialContextFactory);
        }

        final String providerUrl = dataMap.getString(Context.PROVIDER_URL);
        if (providerUrl != null) {
            org.quartz.utils.JndiHelper.validateProviderUrl(providerUrl);
            params.put(Context.PROVIDER_URL, providerUrl);
        }

        final String principal = dataMap.getString(Context.SECURITY_PRINCIPAL);
        if (principal != null) {
            params.put(Context.SECURITY_PRINCIPAL, principal);
        }

        final String credentials = dataMap.getString(Context.SECURITY_CREDENTIALS);
        if (credentials != null) {
            params.put(Context.SECURITY_CREDENTIALS, credentials);
        }

        return params.isEmpty() ? new InitialContext() : new InitialContext(params);
    }
}
