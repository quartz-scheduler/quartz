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
 */

package org.quartz.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import javax.management.ObjectName;

import org.junit.jupiter.api.Test;

public class QuartzSchedulerResourcesTest {

    @Test
    public void testBenignNameAndInstanceIdAreUnchanged() throws Exception {
        String s = QuartzSchedulerResources.generateJMXObjectName("MyScheduler", "NON_CLUSTERED");
        assertEquals("quartz:type=QuartzScheduler,name=MyScheduler,instance=NON_CLUSTERED", s);
        ObjectName on = new ObjectName(s);
        assertFalse(on.isPattern());
        assertEquals("MyScheduler", on.getKeyProperty("name"));
        assertEquals("NON_CLUSTERED", on.getKeyProperty("instance"));
    }

    @Test
    public void testSchedulerNameCannotInjectKeyPropertiesOrBreakParsing() throws Exception {
        ObjectName on = new ObjectName(
                QuartzSchedulerResources.generateJMXObjectName("Quartz,hijack=yes", "inst1"));
        assertEquals(3, on.getKeyPropertyList().size());
        assertEquals("inst1", on.getKeyProperty("instance"));
    }

    @Test
    public void testInstanceIdCannotInjectKeyProperties() throws Exception {
        ObjectName on = new ObjectName(
                QuartzSchedulerResources.generateJMXObjectName("Sched", "node,owner=admin"));
        assertEquals(3, on.getKeyPropertyList().size());
        assertEquals("Sched", on.getKeyProperty("name"));
    }

    @Test
    public void testQuoteInNameStillYieldsParseableName() throws Exception {
        // A '"' used to make the generated string an invalid ObjectName.
        ObjectName on = new ObjectName(
                QuartzSchedulerResources.generateJMXObjectName("Sched\"x", "inst1"));
        assertFalse(on.isPattern());
    }

    @Test
    public void testWildcardInNameDoesNotProduceAPattern() throws Exception {
        // '*' used to turn the registered name into a property pattern.
        ObjectName on = new ObjectName(
                QuartzSchedulerResources.generateJMXObjectName("Sched*", "inst1"));
        assertFalse(on.isPattern());
    }
}
