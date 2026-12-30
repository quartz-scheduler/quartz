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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Hashtable;

import jakarta.jms.Message;
import jakarta.jms.Session;
import javax.naming.ConfigurationException;
import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import javax.naming.spi.InitialContextFactory;

import org.junit.After;
import org.junit.Test;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.jobs.ee.ejb.EJB3InvokerJob;
import org.quartz.jobs.ee.ejb.EJBInvokerJob;
import org.quartz.jobs.ee.jms.JmsHelper;
import org.quartz.jobs.ee.jms.JmsJobException;
import org.quartz.jobs.ee.jms.JmsMessageFactory;
import org.quartz.jobs.ee.jms.SendQueueMessageJob;

public class JndiHelperTest {

    private static final String[] URL_NAMES = {
            "ldap://evil.example.com:389/cn=payload",
            "ldaps://evil.example.com:636/cn=payload",
            "rmi://evil.example.com:1099/payload",
            "dns://evil.example.com/payload",
            "iiop://evil.example.com:3700/payload" };

    private static final String[] NAMES = { "QueueConnectionFactory",
            "jms/QueueConnectionFactory", "java:comp/env/jms/QueueConnectionFactory",
            "java:/ConnectionFactory" };

    private final Recorder recorder = new Recorder();

    @After
    public void clearProperties() {
        System.clearProperty(JndiHelper.ALLOWED_JNDI_SCHEMES);
        System.clearProperty(JndiHelper.ALLOWED_JNDI_FACTORY_CLASSES);
        System.clearProperty(JmsHelper.ALLOWED_MESSAGE_FACTORY_CLASSES);
        TestInitialContextFactory.lastEnvironment = null;
        TestInitialContextFactory.context = null;
    }

    @Test
    public void urlNamesAreNotLookedUp() {
        for (final String name : URL_NAMES) {
            try {
                JndiHelper.lookup(recorder.asContext(), name);
                fail("looked up " + name);
            } catch (NamingException ex) {
                assertTrue(ex.getMessage(), ex.getMessage().contains(JndiHelper.ALLOWED_JNDI_SCHEMES));
            }
            assertNull(name, recorder.name);
        }
    }

    @Test
    public void plainAndJavaNamesAreLookedUp() throws NamingException {
        for (final String name : NAMES) {
            assertSame(name, recorder.value, JndiHelper.lookup(recorder.asContext(), name));
            assertEquals(name, recorder.name);
        }
    }

    @Test
    public void schemeListedInSystemPropertyIsLookedUp() throws NamingException {
        System.setProperty(JndiHelper.ALLOWED_JNDI_SCHEMES, "corbaname, IIOP");
        assertSame(recorder.value,
                JndiHelper.lookup(recorder.asContext(), "iiop://host:3700/ConnectionFactory"));
        assertEquals("iiop://host:3700/ConnectionFactory", recorder.name);
    }

    @Test
    public void initialContextRejectsUnsafeProviderUrl() {
        final JobDataMap dataMap = new JobDataMap();
        dataMap.put(Context.PROVIDER_URL, "ldap://evil.example.com:389/cn=payload");
        try {
            JndiHelper.getInitialContext(dataMap);
            fail("created a context with an LDAP provider URL");
        } catch (NamingException ex) {
            assertTrue(ex.getMessage(), ex.getMessage().contains(JndiHelper.ALLOWED_JNDI_SCHEMES));
        }
    }

    @Test
    public void initialContextRejectsFactoryNotAllowed() {
        final JobDataMap dataMap = new JobDataMap();
        dataMap.put(Context.INITIAL_CONTEXT_FACTORY, TestInitialContextFactory.class.getName());
        try {
            JndiHelper.getInitialContext(dataMap);
            fail("created a context with a job-data supplied factory");
        } catch (NamingException ex) {
            assertTrue(ex.getMessage(), ex.getMessage().contains(JndiHelper.ALLOWED_JNDI_FACTORY_CLASSES));
        }
    }

    @Test
    public void initialContextUsesAllowedFactoryAndPassesEnvironment() throws NamingException {
        System.setProperty(JndiHelper.ALLOWED_JNDI_FACTORY_CLASSES,
                TestInitialContextFactory.class.getName());
        TestInitialContextFactory.context = recorder.asContext();
        final JobDataMap dataMap = new JobDataMap();
        dataMap.put(Context.INITIAL_CONTEXT_FACTORY, TestInitialContextFactory.class.getName());
        dataMap.put(Context.PROVIDER_URL, "java:comp/env/jms");
        dataMap.put(Context.SECURITY_PRINCIPAL, "user");
        dataMap.put(Context.SECURITY_CREDENTIALS, "secret");

        final InitialContext context = JndiHelper.getInitialContext(dataMap);
        try {
            assertSame(recorder.value, context.lookup("QueueConnectionFactory"));
            assertEquals("QueueConnectionFactory", recorder.name);
            assertEquals("java:comp/env/jms",
                    TestInitialContextFactory.lastEnvironment.get(Context.PROVIDER_URL));
            assertEquals("user",
                    TestInitialContextFactory.lastEnvironment.get(Context.SECURITY_PRINCIPAL));
            assertEquals("secret",
                    TestInitialContextFactory.lastEnvironment.get(Context.SECURITY_CREDENTIALS));
        } finally {
            context.close();
        }
    }

    @Test
    public void messageFactoryRequiresName() {
        try {
            JmsHelper.getMessageFactory(null);
            fail("accepted a null message factory");
        } catch (JmsJobException ex) {
            assertTrue(ex.getMessage().contains("required"));
        }
        try {
            JmsHelper.getMessageFactory("  ");
            fail("accepted a blank message factory");
        } catch (JmsJobException ex) {
            assertTrue(ex.getMessage().contains("required"));
        }
    }

    @Test
    public void messageFactoryDoesNotInitializeNonFactoryClass() {
        try {
            JmsHelper.getMessageFactory(NotAMessageFactory.class.getName());
            fail("instantiated a class that is not a JmsMessageFactory");
        } catch (JmsJobException ex) {
            assertTrue(ex.getMessage().contains(JmsMessageFactory.class.getName()));
        }
        assertFalse(InitializationMarker.initialized);
    }

    @Test
    public void messageFactoryCanBeRestrictedWithSystemProperty() throws JmsJobException {
        System.setProperty(JmsHelper.ALLOWED_MESSAGE_FACTORY_CLASSES, "com.example.OtherFactory");
        try {
            JmsHelper.getMessageFactory(TestMessageFactory.class.getName());
            fail("instantiated a message factory that is not allowlisted");
        } catch (JmsJobException ex) {
            assertTrue(ex.getMessage().contains(JmsHelper.ALLOWED_MESSAGE_FACTORY_CLASSES));
        }

        System.setProperty(JmsHelper.ALLOWED_MESSAGE_FACTORY_CLASSES,
                "com.example.OtherFactory, " + TestMessageFactory.class.getName());
        assertTrue(JmsHelper.getMessageFactory(TestMessageFactory.class.getName())
                instanceof TestMessageFactory);
    }

    @Test
    public void sendQueueMessageJobRejectsUrlConnectionFactoryName() {
        final JobDataMap dataMap = new JobDataMap();
        dataMap.put(Context.INITIAL_CONTEXT_FACTORY, TestInitialContextFactory.class.getName());
        dataMap.put(JmsHelper.JMS_CONNECTION_FACTORY_JNDI, "ldap://127.0.0.1:1/cn=payload");
        System.setProperty(JndiHelper.ALLOWED_JNDI_FACTORY_CLASSES,
                TestInitialContextFactory.class.getName());
        TestInitialContextFactory.context = recorder.asContext();

        try {
            new SendQueueMessageJob().execute(jobContext(dataMap));
            fail("job ran the lookup");
        } catch (JobExecutionException ex) {
            assertTrue(ex.getMessage(), ex.getMessage().contains(JndiHelper.ALLOWED_JNDI_SCHEMES));
        }
        assertNull(recorder.name);
    }

    @Test
    public void ejb3InvokerJobRejectsUrlName() {
        final JobDataMap dataMap = new JobDataMap();
        dataMap.put(Context.INITIAL_CONTEXT_FACTORY, TestInitialContextFactory.class.getName());
        dataMap.put(EJBInvokerJob.EJB_JNDI_NAME_KEY, "ldap://127.0.0.1:1/cn=payload");
        dataMap.put(EJBInvokerJob.EJB_METHOD_KEY, "test");
        System.setProperty(JndiHelper.ALLOWED_JNDI_FACTORY_CLASSES,
                TestInitialContextFactory.class.getName());
        TestInitialContextFactory.context = recorder.asContext();

        try {
            new EJB3InvokerJob().execute(jobContext(dataMap));
            fail("job ran the lookup");
        } catch (JobExecutionException ex) {
            assertTrue(String.valueOf(ex.getCause()),
                    ex.getCause() instanceof ConfigurationException);
            assertTrue(ex.getCause().getMessage(),
                    ex.getCause().getMessage().contains(JndiHelper.ALLOWED_JNDI_SCHEMES));
        }
        assertNull(recorder.name);
    }

    private static JobExecutionContext jobContext(final JobDataMap dataMap) {
        return (JobExecutionContext) Proxy.newProxyInstance(
                JndiHelperTest.class.getClassLoader(),
                new Class[] { JobExecutionContext.class }, new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        return "getMergedJobDataMap".equals(method.getName()) ? dataMap : null;
                    }
                });
    }

    /**
     * A <code>Context</code> that records the name it was asked to look up.
     */
    private static final class Recorder implements InvocationHandler {
        private final Object value = new Object();

        private String name;

        Context asContext() {
            return (Context) Proxy.newProxyInstance(JndiHelperTest.class.getClassLoader(),
                    new Class[] { Context.class }, this);
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            if ("lookup".equals(method.getName())) {
                name = (String) args[0];
                return value;
            }
            return null;
        }
    }

    public static final class TestInitialContextFactory implements InitialContextFactory {
        private static Hashtable<?, ?> lastEnvironment;
        private static Context context;

        @Override
        public Context getInitialContext(Hashtable<?, ?> environment) {
            lastEnvironment = new Hashtable<Object, Object>(environment);
            return context;
        }
    }

    public static final class TestMessageFactory implements JmsMessageFactory {
        @Override
        public Message createMessage(JobDataMap jobDataMap, Session session) {
            return null;
        }
    }

    private static final class InitializationMarker {
        private static boolean initialized;
    }

    public static final class NotAMessageFactory {
        static {
            InitializationMarker.initialized = true;
        }
    }
}
