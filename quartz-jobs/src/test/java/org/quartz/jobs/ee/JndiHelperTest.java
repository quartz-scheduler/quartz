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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import javax.naming.Context;
import javax.naming.NamingException;

import org.junit.After;
import org.junit.Test;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.jobs.ee.jms.JmsHelper;
import org.quartz.jobs.ee.jms.SendQueueMessageJob;

public class JndiHelperTest {

    private static final String[] URL_NAMES = {
            "ldap://evil.example.com:389/cn=payload",
            "ldaps://evil.example.com:636/cn=payload",
            "rmi://evil.example.com:1099/payload",
            "dns://evil.example.com/payload" };

    private static final String[] NAMES = { "QueueConnectionFactory",
            "jms/QueueConnectionFactory", "java:comp/env/jms/QueueConnectionFactory",
            "java:/ConnectionFactory" };

    private final Recorder recorder = new Recorder();

    @After
    public void clearAllowedSchemes() {
        System.clearProperty(JndiHelper.ALLOWED_JNDI_SCHEMES);
    }

    @Test
    public void testUrlNamesAreNotLookedUp() {

        for (String name : URL_NAMES) {
            try {
                JndiHelper.lookup(recorder.asContext(), name);
                fail("looked up " + name);
            } catch (NamingException ne) {
                assertTrue(ne.getMessage(),
                        ne.getMessage().contains(JndiHelper.ALLOWED_JNDI_SCHEMES));
            }

            assertNull(name, recorder.name);
        }

    }

    @Test
    public void testPlainAndJavaNamesAreLookedUp() throws NamingException {

        for (String name : NAMES) {
            assertSame(name, recorder.value, JndiHelper.lookup(recorder.asContext(), name));
            assertEquals(name, recorder.name);
        }

    }

    @Test
    public void testSchemeListedInSystemPropertyIsLookedUp() throws NamingException {
        System.setProperty(JndiHelper.ALLOWED_JNDI_SCHEMES, "corbaname, IIOP");

        assertSame(recorder.value,
                JndiHelper.lookup(recorder.asContext(), "iiop://host:3700/ConnectionFactory"));
        assertEquals("iiop://host:3700/ConnectionFactory", recorder.name);
    }

    @Test
    public void testSendQueueMessageJobRejectsUrlConnectionFactoryName() {
        JobDataMap dataMap = new JobDataMap();
        dataMap.put(JmsHelper.JMS_CONNECTION_FACTORY_JNDI, "ldap://127.0.0.1:1/cn=payload");

        try {
            new SendQueueMessageJob().execute(jobContext(dataMap));
            fail("job ran the lookup");
        } catch (JobExecutionException jee) {
            assertTrue(jee.getMessage(),
                    jee.getMessage().contains(JndiHelper.ALLOWED_JNDI_SCHEMES));
        }

    }

    private static JobExecutionContext jobContext(final JobDataMap dataMap) {
        return (JobExecutionContext) Proxy.newProxyInstance(
                JndiHelperTest.class.getClassLoader(),
                new Class[] { JobExecutionContext.class }, new InvocationHandler() {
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

        public Object invoke(Object proxy, Method method, Object[] args) {

            if ("lookup".equals(method.getName())) {
                name = (String) args[0];
                return value;
            }

            return null;
        }

        private Context asContext() {
            return (Context) Proxy.newProxyInstance(Recorder.class.getClassLoader(),
                    new Class[] { Context.class }, this);
        }

    }

}
