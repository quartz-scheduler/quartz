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

package org.quartz.jobs.ee.jms;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

import javax.naming.InitialContext;
import javax.naming.NamingException;

import org.quartz.JobDataMap;
import org.quartz.jobs.ee.JndiHelper;

/**
 * Utility class that aids in the processing of JMS based jobs and sending of
 * <code>jakarta.jms.Message</code>
 * 
 * @author Fernando Ribeiro
 * @author Weston M. Price
 */
public final class JmsHelper {
    public static final String CREDENTIALS = "java.naming.security.credentials";

    public static final String INITIAL_CONTEXT_FACTORY = "java.naming.factory.initial";

    public static final String JMS_ACK_MODE = "jms.acknowledge";

    public static final String JMS_CONNECTION_FACTORY_JNDI = "jms.connection.factory";

    public static final String JMS_DESTINATION_JNDI = "jms.destination";

    public static final String JMS_MSG_FACTORY_CLASS_NAME = "jms.message.factory.class.name";

    /**
     * System property holding a comma separated list of fully qualified
     * {@link JmsMessageFactory} class names that job data may instantiate. If the
     * property is not set, any class implementing {@link JmsMessageFactory} is
     * accepted.
     */
    public static final String ALLOWED_MESSAGE_FACTORY_CLASSES =
            "org.quartz.jobs.ee.jms.allowedMessageFactoryClasses";

    public static final String JMS_PASSWORD = "jms.password";

    public static final String JMS_USE_TXN = "jms.use.transaction";

    public static final String JMS_USER = "jms.user";

    public static final String PRINCIPAL = "java.naming.security.principal";

    public static final String PROVIDER_URL = "java.naming.provider.url";

    public static void closeResource(final Object resource) {

        if (resource == null)
            return;

        try {
            final Method m = resource.getClass().getMethod("close",
                    new Class[0]);

            m.invoke(resource, new Object[0]);
        } catch (final Exception e) {
        }

    }

    public static InitialContext getInitialContext(final JobDataMap dataMap)
            throws NamingException {
        return JndiHelper.getInitialContext(dataMap);
    }

    public static JmsMessageFactory getMessageFactory(final String name)
            throws JmsJobException {

        if (name == null || name.trim().isEmpty()) {
            throw new JmsJobException("JMS message factory class name is required");
        }
        final String className = name.trim();
        if (!isMessageFactoryAllowed(className)) {
            throw new JmsJobException("JMS message factory class '" + className
                    + "' is not allowed. Add it to the system property '"
                    + ALLOWED_MESSAGE_FACTORY_CLASSES + "' if this implementation is required.");
        }
        try {
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            if (loader == null) {
                loader = JmsHelper.class.getClassLoader();
            }
            final Class<?> cls = Class.forName(className, false, loader);
            if (!JmsMessageFactory.class.isAssignableFrom(cls)) {
                throw new JmsJobException("Class '" + className + "' does not implement "
                        + JmsMessageFactory.class.getName());
            }
            return (JmsMessageFactory) cls.getDeclaredConstructor().newInstance();
        } catch (final JmsJobException e) {
            throw e;
        } catch (final Exception e) {
            throw new JmsJobException(e.getMessage(), e);
        }
    }

    private static boolean isMessageFactoryAllowed(final String className) {
        final String value;
        try {
            value = System.getProperty(ALLOWED_MESSAGE_FACTORY_CLASSES);
        } catch (SecurityException e) {
            return true;
        }
        if ((value == null) || value.trim().isEmpty()) {
            return true;
        }
        final Set<String> allowed = new HashSet<String>();
        for (final String part : value.split(",")) {
            final String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                allowed.add(trimmed);
            }
        }
        return allowed.isEmpty() || allowed.contains(className);
    }

    public static boolean isDestinationSecure(final JobDataMap dataMap) {
        return ((dataMap.getString(JmsHelper.JMS_USER) != null) && (dataMap
                .getString(JmsHelper.JMS_PASSWORD) != null));
    }

    public static boolean useTransaction(final JobDataMap dataMap) {
        return dataMap.getBoolean(JMS_USE_TXN);
    }

    private JmsHelper() {
    }

}
