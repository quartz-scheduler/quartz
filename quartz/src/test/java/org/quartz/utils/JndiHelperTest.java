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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Hashtable;

import javax.naming.ConfigurationException;
import javax.naming.Context;
import javax.naming.NamingException;
import javax.naming.spi.InitialContextFactory;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class JndiHelperTest {

    private static final String[] URL_NAMES = {
            "ldap://evil.example.com:389/cn=payload",
            "ldaps://evil.example.com:636/cn=payload",
            "rmi://evil.example.com:1099/payload",
            "dns://evil.example.com/payload",
            "iiop://evil.example.com:3700/payload",
            "corbaname:iiop:evil.example.com#payload" };

    private static final String[] NAMES = { "QueueConnectionFactory",
            "jms/QueueConnectionFactory",
            "java:comp/env/jms/QueueConnectionFactory",
            "java:/ConnectionFactory",
            "Java:comp/UserTransaction" };

    private final Recorder recorder = new Recorder();

    @AfterEach
    void clearProperties() {
        System.clearProperty(JndiHelper.ALLOWED_JNDI_SCHEMES);
        System.clearProperty(JndiHelper.ALLOWED_JNDI_FACTORY_CLASSES);
    }

    @Test
    void urlNamesAreNotLookedUp() {
        for (final String name : URL_NAMES) {
            final ConfigurationException ex = assertThrows(ConfigurationException.class,
                    () -> JndiHelper.lookup(recorder.asContext(), name));
            assertTrue(ex.getMessage().contains(JndiHelper.ALLOWED_JNDI_SCHEMES));
            assertNull(recorder.name, name);
        }
    }

    @Test
    void plainAndJavaNamesAreLookedUp() throws NamingException {
        for (final String name : NAMES) {
            assertSame(recorder.value, JndiHelper.lookup(recorder.asContext(), name), name);
            assertEquals(name, recorder.name);
        }
    }

    @Test
    void schemeListedInSystemPropertyIsLookedUp() throws NamingException {
        System.setProperty(JndiHelper.ALLOWED_JNDI_SCHEMES, " corbaname, IIOP ");
        assertEquals("LDAP", JndiHelper.urlScheme("LDAP://evil.example.com/cn=payload"));
        assertEquals("iiop", JndiHelper.urlScheme("iiop://host:3700/ConnectionFactory"));
        assertNull(JndiHelper.urlScheme("jms/Queue:ConnectionFactory"));

        assertSame(recorder.value, JndiHelper.lookup(recorder.asContext(),
                "iiop://host:3700/ConnectionFactory"));
        assertEquals("iiop://host:3700/ConnectionFactory", recorder.name);
    }

    @Test
    void providerUrlMustUseAllowedScheme() throws NamingException {
        JndiHelper.validateProviderUrl(null);
        JndiHelper.validateProviderUrl("   ");
        JndiHelper.validateProviderUrl("java:comp/env/jndi");

        for (final String url : new String[] { "ldap://evil.example.com:389/cn=payload",
                "LDAP://evil.example.com:389/cn=payload", "rmi://evil.example.com:1099/payload",
                "iiop://evil.example.com:3700", "ldap://a.example.com rmi://b.example.com",
                "evil.example.com:389" }) {
            final ConfigurationException ex = assertThrows(ConfigurationException.class,
                    () -> JndiHelper.validateProviderUrl(url), url);
            assertTrue(ex.getMessage().contains(JndiHelper.ALLOWED_JNDI_SCHEMES));
        }

        System.setProperty(JndiHelper.ALLOWED_JNDI_SCHEMES, "iiop");
        JndiHelper.validateProviderUrl("iiop://host:3700");
    }

    @Test
    void initialContextFactoryIsDeniedByDefault() {
        final ConfigurationException ex = assertThrows(ConfigurationException.class,
                () -> JndiHelper.validateInitialContextFactory(TestInitialContextFactory.class.getName()));
        assertTrue(ex.getMessage().contains(JndiHelper.ALLOWED_JNDI_FACTORY_CLASSES));
        assertFalse(InitializationMarker.initialized);
    }

    @Test
    void allowlistedInitialContextFactoryIsValidatedWithoutInitialization() throws NamingException {
        System.setProperty(JndiHelper.ALLOWED_JNDI_FACTORY_CLASSES,
                "com.example.NotAFactory, " + TestInitialContextFactory.class.getName());

        JndiHelper.validateInitialContextFactory(TestInitialContextFactory.class.getName());
        assertFalse(InitializationMarker.initialized);

        assertThrows(ConfigurationException.class,
                () -> JndiHelper.validateInitialContextFactory(NotAFactory.class.getName()));

        System.setProperty(JndiHelper.ALLOWED_JNDI_FACTORY_CLASSES, "com.example.DoesNotExist");
        assertThrows(ConfigurationException.class,
                () -> JndiHelper.validateInitialContextFactory("com.example.DoesNotExist"));
    }

    @Test
    void blankInitialContextFactoryIsIgnored() throws NamingException {
        JndiHelper.validateInitialContextFactory(null);
        JndiHelper.validateInitialContextFactory(" ");
    }

    private static final class Recorder implements InvocationHandler {
        private final Object value = new Object();

        private String name;

        Context asContext() {
            return (Context) Proxy.newProxyInstance(JndiHelperTest.class.getClassLoader(),
                    new Class<?>[] { Context.class }, this);
        }

        @Override
        public Object invoke(final Object proxy, final Method method, final Object[] args) {
            if ("lookup".equals(method.getName())) {
                name = (String) args[0];
                return value;
            }
            return null;
        }
    }

    private static final class InitializationMarker {
        private static boolean initialized;
    }

    public static final class TestInitialContextFactory implements InitialContextFactory {
        static {
            InitializationMarker.initialized = true;
        }

        @Override
        public Context getInitialContext(final Hashtable<?, ?> environment) {
            return new Recorder().asContext();
        }
    }

    public static final class NotAFactory {
    }
}
