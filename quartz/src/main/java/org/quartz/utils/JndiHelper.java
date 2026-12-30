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

package org.quartz.utils;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import javax.naming.ConfigurationException;
import javax.naming.Context;
import javax.naming.NamingException;
import javax.naming.spi.InitialContextFactory;

/**
 * Shared JNDI lookup hardening used by Quartz and the quartz-jobs module.
 *
 * <p>
 * A JNDI name that carries a URL scheme is not resolved by the configured naming
 * context: {@code javax.naming} hands it to the URL context factory for that
 * scheme, which can contact an arbitrary remote service and turn a returned
 * {@code Reference} into a live object in this JVM. The URL schemes accepted in
 * lookup names and provider URLs are therefore restricted to {@code java} by
 * default. Deployments that need other schemes can list them, comma separated,
 * in the {@link #ALLOWED_JNDI_SCHEMES} system property.
 * </p>
 *
 * <p>
 * Likewise, an explicit {@code java.naming.factory.initial} class can be
 * supplied from untrusted job data; such classes are rejected unless listed in
 * the {@link #ALLOWED_JNDI_FACTORY_CLASSES} system property, and must implement
 * {@link InitialContextFactory}.
 * </p>
 */
public final class JndiHelper {

    /**
     * System property holding a comma separated list of additional JNDI URL
     * schemes allowed in lookup names and provider URLs. The {@code java} scheme
     * is always allowed.
     */
    public static final String ALLOWED_JNDI_SCHEMES = "org.quartz.jndi.allowedSchemes";

    /**
     * System property holding a comma separated list of fully qualified
     * {@link InitialContextFactory} class names allowed to be supplied as
     * {@code java.naming.factory.initial}. Empty by default.
     */
    public static final String ALLOWED_JNDI_FACTORY_CLASSES = "org.quartz.jndi.allowedFactoryClasses";

    private static final String JAVA_SCHEME = "java";

    private JndiHelper() {
    }

    /**
     * Looks up <code>name</code> in <code>context</code> after rejecting names
     * whose URL scheme is not permitted.
     *
     * @param context the naming context to use
     * @param name the JNDI name to look up
     * @return the object bound to <code>name</code>
     * @throws NamingException if the name is rejected or the lookup fails
     */
    public static Object lookup(final Context context, final String name) throws NamingException {
        validateJndiName(name);
        return context.lookup(name);
    }

    /**
     * Rejects a JNDI name whose URL scheme is not permitted.
     *
     * @param name the JNDI name to validate
     * @throws NamingException if the name uses a disallowed URL scheme
     */
    public static void validateJndiName(final String name) throws NamingException {
        final String scheme = urlScheme(name);
        if ((scheme != null) && !allowedSchemes().contains(scheme.toLowerCase(Locale.US))) {
            throw new ConfigurationException(disallowedSchemeMessage("JNDI name '" + name + "'", scheme));
        }
    }

    /**
     * Rejects a JNDI provider URL with a scheme that is not permitted. A provider
     * URL may contain a whitespace separated list of URLs.
     *
     * @param providerUrl the provider URL to validate
     * @throws NamingException if a URL has no scheme or uses a disallowed URL scheme
     */
    public static void validateProviderUrl(final String providerUrl) throws NamingException {
        if ((providerUrl == null) || providerUrl.trim().isEmpty()) {
            return;
        }
        for (final String url : providerUrl.trim().split("\\s+")) {
            final String scheme = urlScheme(url);
            if (scheme == null) {
                throw new ConfigurationException("JNDI provider URL '" + url
                        + "' must specify a URL scheme. Allowed schemes are: " + allowedSchemes());
            }
            if (!allowedSchemes().contains(scheme.toLowerCase(Locale.US))) {
                throw new ConfigurationException(disallowedSchemeMessage("JNDI provider URL '" + url + "'", scheme));
            }
        }
    }

    /**
     * Rejects an explicit <code>java.naming.factory.initial</code> class unless
     * it is allowlisted and implements {@link InitialContextFactory}.
     *
     * @param factoryClassName the fully qualified factory class name to validate
     * @throws NamingException if the class is not allowlisted, cannot be loaded or is not a factory
     */
    public static void validateInitialContextFactory(final String factoryClassName) throws NamingException {
        if ((factoryClassName == null) || factoryClassName.trim().isEmpty()) {
            return;
        }
        final String className = factoryClassName.trim();
        if (!allowedFactoryClasses().contains(className)) {
            throw new ConfigurationException("JNDI InitialContextFactory class '" + className
                    + "' is not allowed. Add it to the system property '"
                    + ALLOWED_JNDI_FACTORY_CLASSES + "' if this factory is required.");
        }
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) {
            loader = JndiHelper.class.getClassLoader();
        }
        final Class<?> factoryClass;
        try {
            factoryClass = Class.forName(className, false, loader);
        } catch (ClassNotFoundException e) {
            throw configurationException("JNDI InitialContextFactory class '" + className + "' was not found.", e);
        } catch (LinkageError e) {
            throw configurationException("JNDI InitialContextFactory class '" + className + "' could not be loaded.", e);
        }
        if (!InitialContextFactory.class.isAssignableFrom(factoryClass)) {
            throw new ConfigurationException("JNDI InitialContextFactory class '" + className
                    + "' does not implement " + InitialContextFactory.class.getName() + ".");
        }
    }

    /**
     * Returns the URL scheme <code>javax.naming</code> reads <code>name</code> as
     * having, or <code>null</code> when it has none. Mirrors
     * {@code javax.naming.spi.NamingManager.getURLScheme(String)}.
     */
    static String urlScheme(final String name) {
        if (name == null) {
            return null;
        }
        final int colon = name.indexOf(':');
        final int slash = name.indexOf('/');
        if ((colon > 0) && ((slash == -1) || (colon < slash))) {
            return name.substring(0, colon);
        }
        return null;
    }

    private static String disallowedSchemeMessage(final String target, final String scheme) {
        return target + " uses the URL scheme '" + scheme
                + "', which is not allowed. Allowed schemes are: " + allowedSchemes()
                + ". Add '" + scheme + "' to the system property '" + ALLOWED_JNDI_SCHEMES
                + "' if this URL scheme is required.";
    }

    private static ConfigurationException configurationException(final String message, final Throwable cause) {
        final ConfigurationException ex = new ConfigurationException(message + " Cause: " + cause);
        ex.setRootCause(cause);
        return ex;
    }

    private static Set<String> allowedSchemes() {
        final Set<String> schemes = new HashSet<>();
        schemes.add(JAVA_SCHEME);
        schemes.addAll(propertyValues(ALLOWED_JNDI_SCHEMES, true));
        return schemes;
    }

    private static Set<String> allowedFactoryClasses() {
        return propertyValues(ALLOWED_JNDI_FACTORY_CLASSES, false);
    }

    private static Set<String> propertyValues(final String propertyName, final boolean lowerCase) {
        final String value;
        try {
            value = System.getProperty(propertyName);
        } catch (SecurityException e) {
            return Collections.emptySet();
        }
        if ((value == null) || value.trim().isEmpty()) {
            return Collections.emptySet();
        }
        final Set<String> values = new HashSet<>();
        for (final String part : value.split(",")) {
            final String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                values.add(lowerCase ? trimmed.toLowerCase(Locale.US) : trimmed);
            }
        }
        return values;
    }
}
